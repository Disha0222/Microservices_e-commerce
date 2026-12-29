package com.shopmesh.gateway.filter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class InternalPathBlockWebFilter implements WebFilter {

    private static final Logger log = LoggerFactory.getLogger(InternalPathBlockWebFilter.class);
    private final GatewayErrorWriter errorWriter;

    public InternalPathBlockWebFilter(GatewayErrorWriter errorWriter) {
        this.errorWriter = errorWriter;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();
        if ("/internal".equals(path) || path.startsWith("/internal/")) {
            log.warn("Blocked external attempt to internal path {}", path);
            return errorWriter.writeError(exchange, HttpStatus.FORBIDDEN, "Access to internal endpoints is forbidden");
        }
        return chain.filter(exchange);
    }
}
