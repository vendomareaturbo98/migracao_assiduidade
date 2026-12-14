package br.com.assiduidade.infra;

import java.util.List;
import java.util.UUID;

import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.core.convert.converter.Converter;
import org.springframework.stereotype.Component;

@Component
public class AcessoJwtAuthenticationConverter implements Converter<Jwt, JwtAuthenticationToken> {
    private final JdbcTemplate jdbc;

    public AcessoJwtAuthenticationConverter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public JwtAuthenticationToken convert(Jwt jwt) {
        if (!"authenticated".equals(jwt.getClaimAsString("role"))
            || !jwt.getAudience().contains("authenticated")) {
            throw new BadCredentialsException("Token não destinado a uma sessão de usuário autenticada.");
        }
        if (!"aal2".equals(jwt.getClaimAsString("aal"))) {
            throw new BadCredentialsException("Autenticação multifator obrigatória.");
        }
        String email = jwt.getClaimAsString("email");
        String subject = jwt.getSubject();
        if (email == null || subject == null) {
            throw new BadCredentialsException("Token sem identificação válida.");
        }

        String perfil;
        try {
            perfil = jdbc.queryForObject(
                """
                SELECT perfil
                FROM public.usuarios_acesso
                WHERE auth_user_id = ?
                  AND LOWER(email) = LOWER(?)
                  AND ativo = TRUE
                """,
                String.class,
                UUID.fromString(subject),
                email
            );
        } catch (EmptyResultDataAccessException | IllegalArgumentException ex) {
            throw new BadCredentialsException("Usuário sem autorização ativa para acessar o sistema.", ex);
        }

        return new JwtAuthenticationToken(
            jwt,
            List.of(new SimpleGrantedAuthority("ROLE_" + perfil)),
            email
        );
    }
}
