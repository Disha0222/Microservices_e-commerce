package com.shopmesh.user.service;

import com.shopmesh.user.dto.AuthResponse;
import com.shopmesh.user.dto.LoginRequest;
import com.shopmesh.user.dto.RegisterRequest;
import com.shopmesh.user.entity.Role;
import com.shopmesh.user.entity.User;
import com.shopmesh.user.exception.DuplicateEmailException;
import com.shopmesh.user.exception.InvalidCredentialsException;
import com.shopmesh.user.exception.UserNotFoundException;
import com.shopmesh.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;

    private PasswordEncoder passwordEncoder;
    private JwtService jwtService;
    private UserService userService;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        jwtService = new JwtService("shopmesh_test_secret_key_must_be_at_least_32_bytes", 3600_000L);
        userService = new UserService(userRepository, passwordEncoder, jwtService);
    }

    @Test
    void registerCreatesCustomerAndIssuesJwt() {
        RegisterRequest req = new RegisterRequest("Disha Kukade", "Disha@Example.com", "Password123!");
        when(userRepository.existsByEmailIgnoreCase("disha@example.com")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(1L);
            return u;
        });

        AuthResponse res = userService.register(req);

        assertThat(res.token()).isNotBlank();
        assertThat(res.user().email()).isEqualTo("disha@example.com");
        assertThat(res.user().role()).isEqualTo(Role.CUSTOMER);
    }

    @Test
    void registerRejectsDuplicateEmail() {
        when(userRepository.existsByEmailIgnoreCase("dup@example.com")).thenReturn(true);

        assertThatThrownBy(() -> userService.register(new RegisterRequest("User", "dup@example.com", "Password123!")))
                .isInstanceOf(DuplicateEmailException.class);
    }

    @Test
    void loginRejectsWrongPassword() {
        User existing = new User("user@example.com", passwordEncoder.encode("CorrectPass1!"), "User", Role.CUSTOMER);
        existing.setId(5L);
        when(userRepository.findByEmailIgnoreCase("user@example.com")).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> userService.login(new LoginRequest("user@example.com", "WrongPass1!")))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void loginRejectsUnknownEmail() {
        when(userRepository.findByEmailIgnoreCase("fake999@gmail.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.login(new LoginRequest("fake999@gmail.com", "Password123!")))
                .isInstanceOf(UserNotFoundException.class)
                .hasMessageContaining("not registered");
    }

    @Test
    void loginSucceedsWithValidCredentials() {
        User existing = new User("user@example.com", passwordEncoder.encode("CorrectPass1!"), "User", Role.CUSTOMER);
        existing.setId(5L);
        when(userRepository.findByEmailIgnoreCase("user@example.com")).thenReturn(Optional.of(existing));

        AuthResponse res = userService.login(new LoginRequest("user@example.com", "CorrectPass1!"));

        assertThat(res.token()).isNotBlank();
        assertThat(res.user().id()).isEqualTo(5L);
    }
}
