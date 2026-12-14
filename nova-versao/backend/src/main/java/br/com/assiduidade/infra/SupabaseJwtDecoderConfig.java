package br.com.assiduidade.infra;

import java.nio.charset.StandardCharsets;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

@Configuration
public class SupabaseJwtDecoderConfig {

    @Bean
    JwtDecoder jwtDecoder(
        @Value("${app.supabase.issuer}") String issuer,
        @Value("${app.supabase.jwks-uri}") String jwksUri,
        @Value("${SUPABASE_JWT_SECRET:}") String legacyJwtSecret
    ) {
        NimbusJwtDecoder decoder;
        if (legacyJwtSecret != null && !legacyJwtSecret.isBlank()) {
            SecretKeySpec secretKey = new SecretKeySpec(
                legacyJwtSecret.getBytes(StandardCharsets.UTF_8),
                "HmacSHA256"
            );
            decoder = NimbusJwtDecoder.withSecretKey(secretKey)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        } else {
            decoder = NimbusJwtDecoder.withJwkSetUri(jwksUri)
                .jwsAlgorithm(SignatureAlgorithm.ES256)
                .jwsAlgorithm(SignatureAlgorithm.RS256)
                .build();
        }

        OAuth2TokenValidator<Jwt> issuerValidator = JwtValidators.createDefaultWithIssuer(issuer);
        decoder.setJwtValidator(issuerValidator);
        return decoder;
    }
}
