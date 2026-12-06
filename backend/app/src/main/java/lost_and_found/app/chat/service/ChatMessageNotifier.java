package lost_and_found.app.chat.service;

import java.util.Map;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lost_and_found.app.chat.realtime.ChatRealtimeSessionRegistry;
import lost_and_found.app.shared.domain.UserSettings;
import lost_and_found.app.shared.infra.UserSettingsRepository;
import lost_and_found.app.shared.service.PushService;

/**
 * Pushes a new-chat-message notification to the recipient when they are not actively connected over
 * the chat WebSocket (an online recipient already sees the message live). Runs asynchronously so
 * sending a message never blocks on push. Gated on the recipient's master Push Notifications toggle;
 * a missing settings row is treated as not eligible, matching {@code FoundMatchNotifier}.
 *
 * <p>Chat content is the two participants' own data, so a short preview is allowed (unlike the
 * found-match nudge, which must leak nothing).
 */
@Service
public class ChatMessageNotifier {

    /** Longest message preview put in a push body. */
    private static final int PREVIEW_MAX = 120;

    private final UserSettingsRepository settingsRepository;
    private final ChatRealtimeSessionRegistry sessionRegistry;
    private final PushService pushService;

    public ChatMessageNotifier(
        UserSettingsRepository settingsRepository,
        ChatRealtimeSessionRegistry sessionRegistry,
        PushService pushService
    ) {
        this.settingsRepository = settingsRepository;
        this.sessionRegistry = sessionRegistry;
        this.pushService = pushService;
    }

    /**
     * @param recipientId the user receiving the message (the thread's other participant)
     * @param senderName the sender's display name (notification title)
     * @param messageText the message body, shown as a trimmed preview
     */
    @Async
    @Transactional(readOnly = true)
    public void notifyNewMessage(Long recipientId, String senderName, String messageText) {
        if (recipientId == null) return;

        // Online: the live WebSocket already delivered the message, so no push.
        if (!sessionRegistry.getSessions(recipientId).isEmpty()) return;

        boolean pushOn = settingsRepository.findById(recipientId)
            .map(UserSettings::isPushNotifications)
            .orElse(false);
        if (!pushOn) return;

        String title = (senderName == null || senderName.isBlank()) ? "New message" : senderName;
        pushService.sendToUser(recipientId, title, preview(messageText), Map.of("type", "chat"));
    }

    private static String preview(String text) {
        if (text == null) return "";
        String trimmed = text.strip();
        return trimmed.length() <= PREVIEW_MAX ? trimmed : trimmed.substring(0, PREVIEW_MAX - 1) + "…";
    }
}
