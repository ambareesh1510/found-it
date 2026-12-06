package lost_and_found.app.shared.infra;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import lost_and_found.app.shared.domain.DeviceToken;

/** APNs device tokens, keyed by id and queried by owner or by the token string. */
@Repository
public interface DeviceTokenRepository extends JpaRepository<DeviceToken, Long> {

    List<DeviceToken> findByUserId(Long userId);

    Optional<DeviceToken> findByToken(String token);

    void deleteByToken(String token);

    void deleteByUserIdAndToken(Long userId, String token);
}
