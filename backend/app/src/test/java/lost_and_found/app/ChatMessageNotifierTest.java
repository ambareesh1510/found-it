package lost_and_found.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.socket.WebSocketSession;

import lost_and_found.app.chat.realtime.ChatRealtimeSessionRegistry;
import lost_and_found.app.chat.service.ChatMessageNotifier;
import lost_and_found.app.shared.domain.User;
import lost_and_found.app.shared.domain.UserSettings;
import lost_and_found.app.shared.infra.UserSettingsRepository;
import lost_and_found.app.test_implementations.RecordingPushService;
import lost_and_found.app.test_implementations.UserSettingsRepositoryTest;

class ChatMessageNotifierTest {

    private static final long RECIPIENT = 10L;

    private UserSettingsRepository settings;
    private ChatRealtimeSessionRegistry sessions;
    private RecordingPushService push;
    private ChatMessageNotifier notifier;

    @BeforeEach
    void setUp() {
        settings = UserSettingsRepositoryTest.inMemory();
        sessions = new ChatRealtimeSessionRegistry();
        push = new RecordingPushService();
        notifier = new ChatMessageNotifier(settings, sessions, push);
    }

    private void giveSettings(long userId, boolean pushOn) {
        User user = User.builder().id(userId).username("u" + userId).email("u" + userId + "@test.com").enabled(true).build();
        settings.save(UserSettings.builder().user(user).userId(userId).pushNotifications(pushOn).build());
    }

    /** A minimal WebSocketSession stub so the registry reports the user as connected. */
    private static WebSocketSession dummySession(String id) {
        return (WebSocketSession) Proxy.newProxyInstance(
            WebSocketSession.class.getClassLoader(),
            new Class<?>[] { WebSocketSession.class },
            (proxy, method, args) -> switch (method.getName()) {
                case "getId" -> id;
                case "toString" -> "session " + id;
                case "hashCode" -> id.hashCode();
                case "equals" -> proxy == args[0];
                default -> throw new UnsupportedOperationException(method.getName());
            });
    }

    @Test
    void pushesAnOfflineRecipientWithTheSenderAndPreview() {
        giveSettings(RECIPIENT, true);

        notifier.notifyNewMessage(RECIPIENT, "Alice", "Hey, is this your wallet?");

        assertTrue(push.pushedUserIds().contains(RECIPIENT));
        RecordingPushService.Push sent = push.lastPushTo(RECIPIENT);
        assertEquals("Alice", sent.title());
        assertEquals("Hey, is this your wallet?", sent.body());
        assertEquals("chat", sent.data().get("type"));
    }

    @Test
    void skipsWhenRecipientHasALiveSession() {
        giveSettings(RECIPIENT, true);
        sessions.register(RECIPIENT, dummySession("s1"));

        notifier.notifyNewMessage(RECIPIENT, "Alice", "Hello");

        assertFalse(push.pushedUserIds().contains(RECIPIENT), "an online recipient already sees the message");
    }

    @Test
    void skipsWhenPushNotificationsOff() {
        giveSettings(RECIPIENT, false);

        notifier.notifyNewMessage(RECIPIENT, "Alice", "Hello");

        assertFalse(push.pushedUserIds().contains(RECIPIENT));
    }

    @Test
    void skipsWhenRecipientHasNoSettingsRow() {
        // No settings saved for RECIPIENT.
        notifier.notifyNewMessage(RECIPIENT, "Alice", "Hello");

        assertFalse(push.pushedUserIds().contains(RECIPIENT));
    }

    @Test
    void truncatesALongPreview() {
        giveSettings(RECIPIENT, true);
        String longText = "x".repeat(300);

        notifier.notifyNewMessage(RECIPIENT, "Alice", longText);

        RecordingPushService.Push sent = push.lastPushTo(RECIPIENT);
        assertTrue(sent.body().length() <= 120, "preview is capped");
        assertTrue(sent.body().endsWith("…"), "truncated preview ends with an ellipsis");
    }
}
