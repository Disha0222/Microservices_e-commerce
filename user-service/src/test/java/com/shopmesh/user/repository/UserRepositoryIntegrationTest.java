package com.shopmesh.user.repository;

import com.shopmesh.user.entity.Role;
import com.shopmesh.user.entity.User;
import com.shopmesh.user.entity.UserAddress;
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

    @Autowired
    private UserAddressRepository userAddressRepository;

    @Test
    void flywayMigratesAndPersistsUserAndAddress() {
        User saved = userRepository.save(new User("integration@shopmesh.local", "$2a$10$hash", "Test User", Role.CUSTOMER));

        assertThat(saved.getId()).isNotNull();
        assertThat(userRepository.findByEmailIgnoreCase("INTEGRATION@SHOPMESH.LOCAL")).isPresent();

        UserAddress address = new UserAddress();
        address.setUserId(saved.getId());
        address.setLabel("Home");
        address.setFullName("Test User");
        address.setPhone("9876543210");
        address.setAddressLine1("Flat 12, Orchid Heights");
        address.setCity("Pune");
        address.setState("Maharashtra");
        address.setPostalCode("411001");
        address.setCountry("India");
        address.setDefaultAddress(true);

        UserAddress savedAddress = userAddressRepository.save(address);
        assertThat(savedAddress.getId()).isNotNull();
        assertThat(userAddressRepository.findByUserIdOrderByDefaultAddressDescIdDesc(saved.getId()))
                .hasSize(1)
                .first()
                .extracting(UserAddress::getCity)
                .isEqualTo("Pune");
    }
}
