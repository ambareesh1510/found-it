package lost_and_found.app.shared.service;

import java.util.Map;

/**
 * Sends a single push notification to one device token. The seam between {@link PushService}
 * (which decides who to notify) and the transport ({@link ApnsPushSender}, or a recording double
 * in tests), so the notification logic is testable without a live APNs connection.
 */
public interface PushSender {

    enum Outcome {
        /** Accepted by the transport. */
        DELIVERED,
        /** The token is no longer valid (APNs Unregistered/BadDeviceToken) — the caller should prune it. */
        TOKEN_INVALID,
        /** A transient or configuration failure; keep the token and try again next time. */
        FAILED
    }

    /**
     * @param deviceToken the APNs device token
     * @param title notification title
     * @param body notification body
     * @param data optional custom key/value pairs delivered with the push (never found-item detail)
     */
    Outcome send(String deviceToken, String title, String body, Map<String, String> data);
}
