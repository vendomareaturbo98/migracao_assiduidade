package br.com.assiduidade.infra;

import java.util.Map;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/api/auth")
public class AcessoController {
    private final AdminSessionService sessions;

    public AcessoController(AdminSessionService sessions) {
        this.sessions = sessions;
    }

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest servletRequest) {
        String clientKey = servletRequest.getRemoteAddr();
        if (sessions.isLoginBlocked(clientKey)) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Muitas tentativas. Aguarde 15 minutos.");
        }
        if (!sessions.credentialsConfigured()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Credenciais administrativas não configuradas no ambiente.");
        }
        if (!sessions.authenticate(request.username(), request.password())) {
            sessions.registerFailedLogin(clientKey);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Usuário ou senha inválidos.");
        }
        sessions.clearFailedLogins(clientKey);
        return new LoginResponse(sessions.createSession(request.username().trim()), request.username().trim(), "ADMIN");
    }

    @GetMapping("/me")
    public Map<String, String> meuAcesso(Authentication authentication) {
        return Map.of("username", authentication.getName(), "perfil", "ADMIN");
    }

    @PostMapping("/logout")
    public Map<String, Boolean> logout(
        @RequestHeader(value = "Authorization", required = false) String authorization
    ) {
        if (authorization != null && authorization.startsWith("Bearer ")) {
            sessions.revoke(authorization.substring(7).trim());
        }
        return Map.of("success", true);
    }

    public record LoginRequest(@NotBlank String username, @NotBlank String password) {}
    public record LoginResponse(String token, String username, String perfil) {}
}
