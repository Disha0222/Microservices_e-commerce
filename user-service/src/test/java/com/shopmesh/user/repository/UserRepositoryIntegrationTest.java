package com.shopmesh.user.repository;

import com.shopmesh.user.entity.Role;
import com.shopmesh.user.entity.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(properties = {"eureka.client.enabled=false"})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers(disabledWithoutDocker = true)
class UserRepositoryIntegrationTest {

    @Container
    @ServiceConnection
    static final MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Autowired
    private UserRepository userRepository;

    @Test
    void flywayMigratesAndPersistsUser() {
        User saved = userRepository.save(new User("integration@shopmesh.local", "$2a$10$hash", "Test User", Role.CUSTOMER));

        assertThat(saved.getId()).isNotNull();
        assertThat(userRepository.findByEmailIgnoreCase("INTEGRATION@SHOPMESH.LOCAL")).isPresent();
    }
}
