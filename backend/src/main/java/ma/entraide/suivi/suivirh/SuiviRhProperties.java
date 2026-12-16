package ma.entraide.suivi.suivirh;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/** Read-only integration with the SUIVI RH internal API. Values come from the environment only (never committed). */
@ConfigurationProperties(prefix = "cef.suivirh")
public record SuiviRhProperties(String baseUrl, String auth, String token, String secret, Duration cacheTtl, Duration timeout) {
    public SuiviRhProperties {
        if (auth == null || auth.isBlank()) auth = "hmac";
        if (cacheTtl == null) cacheTtl = Duration.ofMinutes(5);
        if (timeout == null) timeout = Duration.ofSeconds(20);
    }

    public boolean hmac() { return "hmac".equalsIgnoreCase(auth); }

    /** Base URL set, and the credential matching the chosen method present. */
    public boolean configured() {
        if (baseUrl == null || baseUrl.isBlank()) return false;
        return hmac() ? secret != null && !secret.isBlank() : token != null && !token.isBlank();
    }
}
