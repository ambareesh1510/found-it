package lost_and_found.app.shared.service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import io.jsonwebtoken.Jwts;

/**
 * Delivers pushes to Apple's APNs over HTTP/2 using a provider authentication token (an ES256 JWT
 * signed with the team's {@code .p8} key), mirroring {@link lost_and_found.app.auth.infra.AppleTokenClient}.
 * No extra dependency — Java's {@link HttpClient} speaks HTTP/2 and {@code jjwt} signs the token.
 *
 * <p>Reuses the same Apple key as Sign in with Apple, so the credentials come from {@code APPLE_KEY_ID},
 * {@code APPLE_TEAM_ID} and {@code APPLE_PRIVATE_KEY_PEM}. Disabled until those are set; while disabled,
 * {@link #send} logs and reports {@code FAILED} without contacting Apple, so the app runs locally
 * without Apple credentials (as the Brevo-less {@code EmailService} does for email).
 */
@Component
public class ApnsPushSender implements PushSender {

    private static final Logger log = LoggerFactory.getLogger(ApnsPushSender.class);
    /** APNs provider tokens are valid up to 60 min; refresh comfortably before that. */
    private static final Duration TOKEN_REFRESH = Duration.ofMinutes(45);

    private final HttpClient httpClient = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_2)
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private final String keyId;
    private final String teamId;
    private final String topic;
    private final String host;
    private final PrivateKey privateKey;

    private volatile String cachedToken;
    private volatile Instant cachedTokenAt = Instant.EPOCH;

    public ApnsPushSender(
            @Value("${app.apns.key-id:}") String keyId,
            @Value("${app.apns.team-id:}") String teamId,
            @Value("${app.apns.topic:}") String topic,
            @Value("${app.apns.host:https://api.sandbox.push.apple.com}") String host,
            @Value("${app.apns.private-key-pem:}") String privateKeyPem
    ) {
        this.keyId = keyId == null ? "" : keyId.trim();
        this.teamId = teamId == null ? "" : teamId.trim();
        this.topic = topic == null ? "" : topic.trim();
        this.host = (host == null || host.isBlank()) ? "https://api.sandbox.push.apple.com" : host.trim();
        this.privateKey = (privateKeyPem == null || privateKeyPem.isBlank()) ? null : loadPrivateKey(privateKeyPem);
    }

    boolean isConfigured() {
        return privateKey != null && !keyId.isEmpty() && !teamId.isEmpty() && !topic.isEmpty();
    }

    @Override
    public Outcome send(String deviceToken, String title, String body, Map<String, String> data) {
        if (!isConfigured()) {
            log.debug("APNs push not sent: APNs is not configured (set the APPLE_* key vars).");
            return Outcome.FAILED;
        }
        if (deviceToken == null || deviceToken.isBlank()) return Outcome.FAILED;

        String payload = buildPayload(title, body, data);
        HttpRequest request = HttpRequest.newBuilder(URI.create(host + "/3/device/" + deviceToken))
                .timeout(Duration.ofSeconds(15))
                .header("authorization", "bearer " + providerToken())
                .header("apns-topic", topic)
                .header("apns-push-type", "alert")
                .POST(HttpRequest.BodyPublishers.ofString(payload))
                .build();

        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            int status = response.statusCode();
            if (status == 200) return Outcome.DELIVERED;

            String reason = extractReason(response.body());
            // 410 Unregistered, or 400 BadDeviceToken/DeviceTokenNotForTopic => the token is dead.
            if (status == 410
                    || "Unregistered".equals(reason)
                    || "BadDeviceToken".equals(reason)
                    || "DeviceTokenNotForTopic".equals(reason)) {
                return Outcome.TOKEN_INVALID;
            }
            log.warn("APNs returned HTTP {} ({})", status, reason == null ? "no reason" : reason);
            return Outcome.FAILED;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("APNs request was interrupted");
            return Outcome.FAILED;
        } catch (Exception e) {
            log.warn("APNs request failed: {}", e.getMessage());
            return Outcome.FAILED;
        }
    }

    /** Builds (and caches for {@link #TOKEN_REFRESH}) the APNs provider JWT: header kid, claims iss+iat. */
    private String providerToken() {
        String token = cachedToken;
        if (token != null && Instant.now().isBefore(cachedTokenAt.plus(TOKEN_REFRESH))) {
            return token;
        }
        synchronized (this) {
            if (cachedToken != null && Instant.now().isBefore(cachedTokenAt.plus(TOKEN_REFRESH))) {
                return cachedToken;
            }
            Instant now = Instant.now();
            cachedToken = Jwts.builder()
                    .header().keyId(keyId).and()
                    .issuer(teamId)
                    .issuedAt(Date.from(now))
                    .signWith(privateKey, Jwts.SIG.ES256)
                    .compact();
            cachedTokenAt = now;
            return cachedToken;
        }
    }

    /** {"aps":{"alert":{"title":..,"body":..},"sound":"default"}, <custom data>}. No found-item detail. */
    private static String buildPayload(String title, String body, Map<String, String> data) {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"aps\":{\"alert\":{\"title\":").append(json(title))
          .append(",\"body\":").append(json(body)).append("},\"sound\":\"default\"}");
        if (data != null) {
            for (Map.Entry<String, String> e : data.entrySet()) {
                sb.append(',').append(json(e.getKey())).append(':').append(json(e.getValue()));
            }
        }
        return sb.append('}').toString();
    }

    /** Reads the {@code reason} field out of an APNs error body without a JSON parser. */
    private static String extractReason(String body) {
        if (body == null) return null;
        int i = body.indexOf("\"reason\"");
        if (i < 0) return null;
        int colon = body.indexOf(':', i);
        int firstQuote = body.indexOf('"', colon + 1);
        int secondQuote = body.indexOf('"', firstQuote + 1);
        if (firstQuote < 0 || secondQuote < 0) return null;
        return body.substring(firstQuote + 1, secondQuote);
    }

    /** Parses the Apple {@code .p8} (a PKCS#8 EC private key). Same key/handling as AppleTokenClient. */
    private static PrivateKey loadPrivateKey(String pem) {
        try {
            String normalized = pem.replace("\\n", "\n").trim();
            String header = "-----BEGIN PRIVATE KEY-----";
            String footer = "-----END PRIVATE KEY-----";
            int start = normalized.indexOf(header);
            int end = normalized.indexOf(footer);
            if (start < 0 || end < 0) {
                throw new IllegalArgumentException("expected a PKCS#8 PEM block");
            }
            byte[] der = Base64.getDecoder().decode(
                normalized.substring(start + header.length(), end).replaceAll("\\s", ""));
            return KeyFactory.getInstance("EC").generatePrivate(new PKCS8EncodedKeySpec(der));
        } catch (Exception e) {
            throw new IllegalStateException("APPLE_PRIVATE_KEY_PEM is not a valid EC private key (.p8).", e);
        }
    }

    /** Encodes a string as a JSON string literal. */
    private static String json(String value) {
        if (value == null) value = "";
        StringBuilder out = new StringBuilder("\"");
        for (char c : value.toCharArray()) {
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        return out.append('"').toString();
    }
}
