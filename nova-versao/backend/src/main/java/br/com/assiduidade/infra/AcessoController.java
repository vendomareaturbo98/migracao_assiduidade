package br.com.assiduidade.infra;

import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/acesso")
public class AcessoController {

    @GetMapping("/me")
    public PerfilResponse meuAcesso(Authentication authentication) {
        JwtAuthenticationToken token = (JwtAuthenticationToken) authentication;
        Set<String> perfis = authentication.getAuthorities().stream()
            .map(authority -> authority.getAuthority().replace("ROLE_", ""))
            .collect(Collectors.toSet());
        return new PerfilResponse(
            token.getToken().getSubject(),
            token.getToken().getClaimAsString("email"),
            perfis.contains("ADMIN") ? "ADMIN" : "CONSULTA"
        );
    }

    public record PerfilResponse(String authUserId, String email, String perfil) {}
}
