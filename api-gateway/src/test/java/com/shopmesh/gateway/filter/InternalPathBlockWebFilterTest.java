package com.shopmesh.gateway.filter;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;
import tools.jackson.databind.ObjectMapper;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;

class InternalPathBlockWebFilterTest {

    private final InternalPathBlockWebFilter filter =
            new InternalPathBlockWebFilter(new GatewayErrorWriter(new ObjectMapper()));

    @Test
    void blocksInternalEndpointsWith403BeforeRouting() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.patch("/internal/products/1/stock").build());
        AtomicBoolean invoked = new AtomicBoolean(false);
        WebFilterChain chain = ex -> {
            invoked.set(true);
            return Mono.empty();
        };

        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();
        assertThat(invoked.get()).isFalse();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void allowsNonInternalPathToContinue() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/products").build());
        AtomicBoolean invoked = new AtomicBoolean(false);
        WebFilterChain chain = ex -> {
            invoked.set(true);
            return Mono.empty();
        };

        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();
        assertThat(invoked.get()).isTrue();
    }
}
