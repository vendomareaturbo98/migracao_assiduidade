package br.com.assiduidade.infra;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class AdminSessionService {
    private static final long SESSION_SECONDS = 8 * 60 * 60;
    private final String configuredUsername;
    private final String configuredPassword;
    private final SecureRandom random = new SecureRandom();
    private final Map<String, SessionEntry> sessions = new ConcurrentHashMap<>();
    private final Map<String, FailureEntry> failedLogins = new ConcurrentHashMap<>();

    public AdminSessionService(
        @Value("${APP_ADMIN_USERNAME:}") String configuredUsername,
        @Value("${APP_ADMIN_PASSWORD:}") String configuredPassword
    ) {
        this.configuredUsername = configuredUsername == null ? "" : configuredUsername.trim();
        this.configuredPassword = configuredPassword == null ? "" : configuredPassword;
    }

    public boolean credentialsConfigured() {
        return !configuredUsername.isBlank() && configuredPassword.length() >= 14;
    }

    public boolean authenticate(String username, String password) {
        if (!credentialsConfigured() || username == null || password == null) return false;
        byte[] expectedUser = configuredUsername.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        byte[] suppliedUser = username.trim().getBytes(java.nio.charset.StandardCharsets.UTF_8);
        byte[] expectedPassword = configuredPassword.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        byte[] suppliedPassword = password.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        return java.security.MessageDigest.isEqual(expectedUser, suppliedUser)
            & java.security.MessageDigest.isEqual(expectedPassword, suppliedPassword);
    }

    public boolean isLoginBlocked(String clientKey) {
        FailureEntry entry = failedLogins.get(clientKey);
        if (entry == null || entry.blockedUntil() == null) return false;
        if (entry.blockedUntil().isAfter(Instant.now())) return true;
        failedLogins.remove(clientKey);
        return false;
    }

    public void registerFailedLogin(String clientKey) {
        failedLogins.compute(clientKey, (key, previous) -> {
            int attempts = previous == null ? 1 : previous.attempts() + 1;
            Instant blockedUntil = attempts >= 5 ? Instant.now().plusSeconds(15 * 60) : null;
            return new FailureEntry(attempts, blockedUntil);
        });
    }

    public void clearFailedLogins(String clientKey) {
        failedLogins.remove(clientKey);
    }

    public String createSession(String username) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        sessions.put(token, new SessionEntry(username, Instant.now().plusSeconds(SESSION_SECONDS)));
        return token;
    }

    public String validate(String token) {
        if (token == null || token.isBlank()) return null;
        SessionEntry entry = sessions.get(token);
        if (entry == null) return null;
        if (entry.expiresAt().isBefore(Instant.now())) {
            sessions.remove(token);
            return null;
        }
        return entry.username();
    }

    public void revoke(String token) {
        if (token != null) sessions.remove(token);
    }

    private record SessionEntry(String username, Instant expiresAt) {}
    private record FailureEntry(int attempts, Instant blockedUntil) {}
}
