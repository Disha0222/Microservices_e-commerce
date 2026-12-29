package com.shopmesh.product.repository;

import com.shopmesh.product.entity.Product;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.domain.PageRequest;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(properties = {"eureka.client.enabled=false"})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers(disabledWithoutDocker = true)
class ProductRepositoryIntegrationTest {

    @Container
    @ServiceConnection
    static final MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Autowired
    private ProductRepository productRepository;

    @Test
    void flywaySeedsCatalogAndAtomicStockDecrementWorks() {
        var page = productRepository.searchActiveProducts("running", "Footwear", null, new BigDecimal("2000.00"), PageRequest.of(0, 10));
        assertThat(page.getContent()).isNotEmpty();

        Product first = page.getContent().get(0);
        int initialStock = first.getStock();

        int decremented = productRepository.decrementStockIfAvailable(first.getId(), 2);
        assertThat(decremented).isEqualTo(1);
        assertThat(productRepository.findById(first.getId()).orElseThrow().getStock()).isEqualTo(initialStock - 2);

        int oversold = productRepository.decrementStockIfAvailable(first.getId(), initialStock + 100);
        assertThat(oversold).isEqualTo(0);
    }
}
