package lost_and_found.app.test_implementations;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import lost_and_found.app.shared.service.PushSender;

/**
 * A {@link PushSender} that records sends instead of contacting APNs, and lets a test force an
 * outcome (e.g. {@code TOKEN_INVALID}) or an exception for a given device token.
 */
public class RecordingPushSender implements PushSender {

    public record Sent(String token, String title, String body, Map<String, String> data) {}

    private final List<Sent> sent = new ArrayList<>();
    private final Map<String, Outcome> outcomeByToken = new HashMap<>();
    private final java.util.Set<String> throwForToken = new java.util.HashSet<>();

    @Override
    public Outcome send(String deviceToken, String title, String body, Map<String, String> data) {
        if (throwForToken.contains(deviceToken)) {
            throw new RuntimeException("simulated send failure for " + deviceToken);
        }
        sent.add(new Sent(deviceToken, title, body, data));
        return outcomeByToken.getOrDefault(deviceToken, Outcome.DELIVERED);
    }

    /** Make the given token report back as invalid, so the service prunes it. */
    public void markInvalid(String token) {
        outcomeByToken.put(token, Outcome.TOKEN_INVALID);
    }

    /** Make a send to the given token throw. */
    public void throwOn(String token) {
        throwForToken.add(token);
    }

    public List<Sent> sent() {
        return sent;
    }

    public List<String> sentTokens() {
        return sent.stream().map(Sent::token).toList();
    }
}
