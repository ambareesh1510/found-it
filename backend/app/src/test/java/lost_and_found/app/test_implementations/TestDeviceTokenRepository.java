package lost_and_found.app.test_implementations;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

import lost_and_found.app.shared.domain.DeviceToken;
import lost_and_found.app.shared.infra.DeviceTokenRepository;

/**
 * In-memory {@link DeviceTokenRepository} double keyed by the token string. Implements only the
 * methods {@code PushService} uses; anything else fails loudly.
 */
public final class TestDeviceTokenRepository {

    private TestDeviceTokenRepository() {}

    public static DeviceTokenRepository inMemory() {
        Map<String, DeviceToken> byToken = new ConcurrentHashMap<>();
        AtomicLong nextId = new AtomicLong(1);

        return (DeviceTokenRepository) Proxy.newProxyInstance(
            DeviceTokenRepository.class.getClassLoader(),
            new Class<?>[] { DeviceTokenRepository.class },
            (proxy, method, args) -> switch (method.getName()) {
                case "save", "saveAndFlush" -> {
                    DeviceToken t = (DeviceToken) args[0];
                    if (t.getId() == null) t.setId(nextId.getAndIncrement());
                    byToken.put(t.getToken(), t);
                    yield t;
                }
                case "findByToken" -> Optional.ofNullable(byToken.get((String) args[0]));
                case "findByUserId" -> {
                    Long userId = (Long) args[0];
                    List<DeviceToken> out = new ArrayList<>();
                    for (DeviceToken t : byToken.values()) {
                        if (userId.equals(t.getUserId())) out.add(t);
                    }
                    yield out;
                }
                case "deleteByToken" -> {
                    byToken.remove((String) args[0]);
                    yield null;
                }
                case "deleteByUserIdAndToken" -> {
                    DeviceToken t = byToken.get((String) args[1]);
                    if (t != null && ((Long) args[0]).equals(t.getUserId())) {
                        byToken.remove((String) args[1]);
                    }
                    yield null;
                }
                case "findAll" -> new ArrayList<>(byToken.values());
                case "toString" -> "DeviceTokenRepository test double";
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == args[0];
                default -> throw new UnsupportedOperationException(
                    "DeviceTokenRepository." + method.getName() + " is not implemented by this test double.");
            });
    }

    /** Snapshot of the tokens currently stored, for assertions. */
    public static List<String> tokensIn(DeviceTokenRepository repo) {
        return repo.findAll().stream().map(DeviceToken::getToken).toList();
    }
}
