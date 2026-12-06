package lost_and_found.app.shared.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * Request body for registering or removing a push device token.
 *
 * @param token the APNs device token from the native app
 * @param platform optional platform tag (defaults to "ios" server-side)
 */
public record DeviceTokenDTO(
    @NotBlank(message = "token is required") String token,
    String platform
) {}
