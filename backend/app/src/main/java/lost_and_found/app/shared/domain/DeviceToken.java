package lost_and_found.app.shared.domain;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * An APNs device token a user's iOS app registered for push. One row per device token; the same
 * user may have several (multiple devices). {@code user_id} carries a DB foreign key to {@code users}
 * with {@code ON DELETE CASCADE} (see {@code postgres/03-device-tokens.sql}), so deleting an account
 * removes its tokens. No JPA association is modelled — the service only ever needs the id.
 */
@Entity
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "device_tokens")
public class DeviceToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    /** The opaque APNs device token. Unique: a device registers exactly one row. */
    @Column(name = "token", nullable = false, unique = true)
    private String token;

    /** Platform tag, currently always {@code "ios"}; present so Android can be added without a schema change. */
    @Column(name = "platform", nullable = false)
    private String platform;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "last_seen_at", nullable = false)
    private Instant lastSeenAt;
}
