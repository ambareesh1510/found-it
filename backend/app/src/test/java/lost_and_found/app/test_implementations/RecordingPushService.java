package lost_and_found.app.test_implementations;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import lost_and_found.app.shared.service.PushService;

/**
 * A {@link PushService} that records {@code sendToUser} calls instead of talking to APNs, so a
 * notifier test can assert who was pushed and with what (title/body/data).
 */
public class RecordingPushService extends PushService {

    public record Push(Long userId, String title, String body, Map<String, String> data) {}

    private final List<Push> pushes = new ArrayList<>();

    public RecordingPushService() {
        super(null, null);
    }

    @Override
    public void sendToUser(Long userId, String title, String body, Map<String, String> data) {
        pushes.add(new Push(userId, title, body, data));
    }

    public List<Push> pushes() {
        return pushes;
    }

    public List<Long> pushedUserIds() {
        return pushes.stream().map(Push::userId).toList();
    }

    public Push lastPushTo(Long userId) {
        return pushes.stream().filter(p -> userId.equals(p.userId())).reduce((a, b) -> b).orElse(null);
    }
}
