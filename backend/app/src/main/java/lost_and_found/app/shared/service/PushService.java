package lost_and_found.app.shared.service;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import lost_and_found.app.shared.domain.DeviceToken;
import lost_and_found.app.shared.infra.DeviceTokenRepository;

/**
 * Registers device tokens and delivers push notifications to a user's devices. Delivery is
 * best-effort: a failed send never throws to the caller, and a token APNs rejects as invalid is
 * pruned. Callers are the async notifiers ({@code FoundMatchNotifier}, {@code ChatMessageNotifier}),
 * so {@link #sendToUser} runs in its own transaction regardless of the caller's.
 *
 * <p>Payloads must never carry found-item detail — see {@code docs/security.md}.
 */
@Service
public class PushService {

    private static final Logger log = LoggerFactory.getLogger(PushService.class);

    private final DeviceTokenRepository deviceTokenRepository;
    private final PushSender pushSender;

    public PushService(DeviceTokenRepository deviceTokenRepository, PushSender pushSender) {
        this.deviceTokenRepository = deviceTokenRepository;
        this.pushSender = pushSender;
    }

    /**
     * Registers or refreshes a device token for a user. Upserts by token, so re-registering the same
     * device updates {@code lastSeenAt}; if the token was previously another user's (a device handed
     * over, or a shared simulator), it is reassigned to the current user.
     */
    @Transactional
    public void registerToken(Long userId, String token, String platform) {
        if (userId == null || token == null || token.isBlank()) return;
        String normalizedPlatform = (platform == null || platform.isBlank()) ? "ios" : platform.trim();
        Instant now = Instant.now();

        DeviceToken row = deviceTokenRepository.findByToken(token).orElseGet(DeviceToken::new);
        if (row.getCreatedAt() == null) row.setCreatedAt(now);
        row.setUserId(userId);
        row.setToken(token);
        row.setPlatform(normalizedPlatform);
        row.setLastSeenAt(now);
        deviceTokenRepository.save(row);
    }

    /** Removes a token, but only if it belongs to the given user (called on logout). */
    @Transactional
    public void removeToken(Long userId, String token) {
        if (userId == null || token == null) return;
        deviceTokenRepository.deleteByUserIdAndToken(userId, token);
    }

    /**
     * Sends a push to every device of {@code userId}. Runs in its own transaction so pruning an
     * invalid token commits independently of an async caller's (possibly read-only) transaction.
     * One token's failure does not stop the others.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void sendToUser(Long userId, String title, String body, Map<String, String> data) {
        if (userId == null) return;
        List<DeviceToken> tokens = deviceTokenRepository.findByUserId(userId);
        for (DeviceToken device : tokens) {
            try {
                PushSender.Outcome outcome = pushSender.send(device.getToken(), title, body, data);
                if (outcome == PushSender.Outcome.TOKEN_INVALID) {
                    deviceTokenRepository.deleteByToken(device.getToken());
                    log.debug("Pruned invalid device token for user {}", userId);
                }
            } catch (Exception e) {
                // Best-effort: log and keep notifying the rest.
                log.warn("Push to user {} token failed: {}", userId, e.getMessage());
            }
        }
    }

    /** Convenience for a push with no custom data payload. */
    public void sendToUser(Long userId, String title, String body) {
        sendToUser(userId, title, body, Map.of());
    }

    /** Test/diagnostic helper: whether a user currently has any registered device. */
    @Transactional(readOnly = true)
    public boolean hasDevices(Long userId) {
        Optional<DeviceToken> any = deviceTokenRepository.findByUserId(userId).stream().findFirst();
        return any.isPresent();
    }
}
