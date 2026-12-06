package lost_and_found.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import lost_and_found.app.shared.infra.DeviceTokenRepository;
import lost_and_found.app.shared.service.PushService;
import lost_and_found.app.test_implementations.RecordingPushSender;
import lost_and_found.app.test_implementations.TestDeviceTokenRepository;

class PushServiceTest {

    private static final long USER = 1L;
    private static final long OTHER_USER = 2L;

    private DeviceTokenRepository tokens;
    private RecordingPushSender sender;
    private PushService push;

    @BeforeEach
    void setUp() {
        tokens = TestDeviceTokenRepository.inMemory();
        sender = new RecordingPushSender();
        push = new PushService(tokens, sender);
    }

    @Test
    void registersAndSendsToAllOfAUsersDevices() {
        push.registerToken(USER, "tok-a", "ios");
        push.registerToken(USER, "tok-b", "ios");

        push.sendToUser(USER, "Title", "Body", Map.of());

        assertTrue(sender.sentTokens().contains("tok-a"));
        assertTrue(sender.sentTokens().contains("tok-b"));
        assertEquals(2, sender.sent().size());
    }

    @Test
    void reRegisteringTheSameTokenDoesNotDuplicate() {
        push.registerToken(USER, "tok-a", "ios");
        push.registerToken(USER, "tok-a", "ios");

        assertEquals(1, TestDeviceTokenRepository.tokensIn(tokens).size());
    }

    @Test
    void prunesATokenApnsReportsInvalid() {
        push.registerToken(USER, "dead", "ios");
        push.registerToken(USER, "live", "ios");
        sender.markInvalid("dead");

        push.sendToUser(USER, "Title", "Body", Map.of());

        assertFalse(TestDeviceTokenRepository.tokensIn(tokens).contains("dead"), "invalid token pruned");
        assertTrue(TestDeviceTokenRepository.tokensIn(tokens).contains("live"), "valid token kept");
    }

    @Test
    void oneFailedSendDoesNotStopTheRest() {
        push.registerToken(USER, "boom", "ios");
        push.registerToken(USER, "ok", "ios");
        sender.throwOn("boom");

        push.sendToUser(USER, "Title", "Body", Map.of());

        assertTrue(sender.sentTokens().contains("ok"), "a failure for one device must not block others");
    }

    @Test
    void sendingToAUserWithNoDevicesIsANoOp() {
        push.sendToUser(USER, "Title", "Body", Map.of());

        assertTrue(sender.sent().isEmpty());
    }

    @Test
    void removeTokenOnlyRemovesTheOwnersToken() {
        push.registerToken(USER, "mine", "ios");

        // A different user cannot remove it.
        push.removeToken(OTHER_USER, "mine");
        assertTrue(TestDeviceTokenRepository.tokensIn(tokens).contains("mine"));

        // The owner can.
        push.removeToken(USER, "mine");
        assertFalse(TestDeviceTokenRepository.tokensIn(tokens).contains("mine"));
    }
}
