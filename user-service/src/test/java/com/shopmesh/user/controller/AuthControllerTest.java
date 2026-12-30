package com.shopmesh.user.controller;

import com.shopmesh.user.config.GatewayHeaderAuthFilter;
import com.shopmesh.user.config.RateLimitFilter;
import com.shopmesh.user.config.SecurityConfig;
import com.shopmesh.user.dto.AuthResponse;
import com.shopmesh.user.dto.UserResponse;
import com.shopmesh.user.entity.Role;
import com.shopmesh.user.exception.UserNotFoundException;
import com.shopmesh.user.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {AuthController.class, UserController.class})
@Import({SecurityConfig.class, GatewayHeaderAuthFilter.class, RateLimitFilter.class})
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserService userService;

    @Test
    void registerValidatesAndReturns201() throws Exception {
        UserResponse user = new UserResponse(1L, "disha@example.com", "Disha", Role.CUSTOMER, Instant.now());
        when(userService.register(any())).thenReturn(new AuthResponse("jwt-token", "Bearer", 86400000L, user));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Disha\",\"email\":\"disha@example.com\",\"password\":\"Password123!\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").value("jwt-token"))
                .andExpect(jsonPath("$.user.role").value("CUSTOMER"));
    }

    @Test
    void registerRejectsInvalidEmailDomainWith400() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Disha\",\"email\":\"disha@gmai.com\",\"password\":\"Password123!\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Email domain 'gmai.com' looks misspelled. Did you mean 'gmail.com'?"));
    }

    @Test
    void registerRejectsWeakPasswordWith400() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Disha\",\"email\":\"disha@gmail.com\",\"password\":\"password123\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Password must contain: 1 uppercase letter (A-Z), 1 special character (e.g. @, #, $, !)."));
    }

    @Test
    void loginWithUnregisteredEmailReturns404WithClearMessage() throws Exception {
        when(userService.login(any())).thenThrow(new UserNotFoundException("User is not registered. Please register first."));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"fake999@gmail.com\",\"password\":\"Password123!\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("User is not registered. Please register first."));
    }

    @Test
    void getMeWithoutGatewayHeadersReturns401() throws Exception {
        mockMvc.perform(get("/api/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void getMeWithGatewayHeadersReturns200() throws Exception {
        UserResponse user = new UserResponse(7L, "disha@example.com", "Disha", Role.CUSTOMER, Instant.now());
        when(userService.getProfile(7L)).thenReturn(user);

        mockMvc.perform(get("/api/users/me")
                        .header("X-User-Id", "7")
                        .header("X-User-Role", "CUSTOMER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(7));
    }
}
