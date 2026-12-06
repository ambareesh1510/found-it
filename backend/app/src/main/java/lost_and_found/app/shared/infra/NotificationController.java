package lost_and_found.app.shared.infra;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.core.annotation.AuthenticationPrincipal;

import lost_and_found.app.shared.domain.User;
import lost_and_found.app.shared.dto.DeviceTokenDTO;
import lost_and_found.app.shared.service.PushService;

/**
 * Register/unregister the caller's APNs device token. The controller stays thin: it checks only
 * authentication and delegates to {@link PushService}, which binds the token to the authenticated
 * user (the token is always the caller's — no cross-user access is possible).
 */
@RestController
@RequestMapping("/notifications")
public class NotificationController {

    private final PushService pushService;

    public NotificationController(PushService pushService) {
        this.pushService = pushService;
    }

    @PostMapping("/device-token")
    public ResponseEntity<Void> register(
        @AuthenticationPrincipal User user,
        @Valid @RequestBody DeviceTokenDTO req
    ) {
        if (user == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        pushService.registerToken(user.getId(), req.token(), req.platform());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/device-token")
    public ResponseEntity<Void> remove(
        @AuthenticationPrincipal User user,
        @Valid @RequestBody DeviceTokenDTO req
    ) {
        if (user == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        pushService.removeToken(user.getId(), req.token());
        return ResponseEntity.noContent().build();
    }
}
