package com.shopmesh.user.config;

import com.shopmesh.user.entity.Role;
import com.shopmesh.user.entity.User;
import com.shopmesh.user.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.seed-demo-admin.enabled", havingValue = "true")
public class DemoAdminInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoAdminInitializer.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String adminEmail;
    private final String adminPassword;
    private final String adminName;

    public DemoAdminInitializer(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            @Value("${app.seed-demo-admin.email:}") String adminEmail,
            @Value("${app.seed-demo-admin.password:}") String adminPassword,
            @Value("${app.seed-demo-admin.name:ShopMesh Admin}") String adminName) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.adminEmail = adminEmail;
        this.adminPassword = adminPassword;
        this.adminName = adminName;
    }

    @Override
    public void run(String... args) {
        if (adminEmail == null || adminEmail.isBlank() || adminPassword == null || adminPassword.isBlank()) {
            return;
        }
        String normalized = adminEmail.trim().toLowerCase();
        if (!userRepository.existsByEmailIgnoreCase(normalized)) {
            User admin = new User(normalized, passwordEncoder.encode(adminPassword), adminName, Role.ADMIN);
            userRepository.save(admin);
            log.info("Seeded initial ADMIN account for email={}", normalized);
        }
    }
}
