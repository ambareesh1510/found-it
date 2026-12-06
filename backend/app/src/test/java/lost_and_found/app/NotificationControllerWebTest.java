package lost_and_found.app;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import lost_and_found.app.shared.domain.User;
import lost_and_found.app.shared.infra.DeviceTokenRepository;
import lost_and_found.app.shared.infra.GlobalExceptionHandler;
import lost_and_found.app.shared.infra.NotificationController;
import lost_and_found.app.shared.service.PushService;
import lost_and_found.app.test_implementations.RecordingPushSender;
import lost_and_found.app.test_implementations.TestDeviceTokenRepository;

class NotificationControllerWebTest {

    private DeviceTokenRepository tokens;
    private MockMvc mockMvc;
    private User alice;

    @BeforeEach
    void setUp() {
        tokens = TestDeviceTokenRepository.inMemory();
        PushService pushService = new PushService(tokens, new RecordingPushSender());

        mockMvc = MockMvcBuilders
            .standaloneSetup(new NotificationController(pushService))
            .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

        alice = User.builder().id(1L).username("alice").email("alice@test.com").enabled(true).build();
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private void signIn(User user) {
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
    }

    @Test
    void register_requiresAuthentication() throws Exception {
        mockMvc.perform(post("/notifications/device-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"tok-1\"}"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void register_storesTheToken() throws Exception {
        signIn(alice);

        mockMvc.perform(post("/notifications/device-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"tok-1\",\"platform\":\"ios\"}"))
            .andExpect(status().isNoContent());

        assertTrue(TestDeviceTokenRepository.tokensIn(tokens).contains("tok-1"));
    }

    @Test
    void register_rejectsBlankToken() throws Exception {
        signIn(alice);

        mockMvc.perform(post("/notifications/device-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"   \"}"))
            .andExpect(status().isBadRequest());
    }

    @Test
    void remove_requiresAuthentication() throws Exception {
        mockMvc.perform(delete("/notifications/device-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"tok-1\"}"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void remove_deletesTheOwnersToken() throws Exception {
        signIn(alice);
        mockMvc.perform(post("/notifications/device-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"tok-1\"}"))
            .andExpect(status().isNoContent());

        mockMvc.perform(delete("/notifications/device-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"tok-1\"}"))
            .andExpect(status().isNoContent());

        assertFalse(TestDeviceTokenRepository.tokensIn(tokens).contains("tok-1"));
    }
}
