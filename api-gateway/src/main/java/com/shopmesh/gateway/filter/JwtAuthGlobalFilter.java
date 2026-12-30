package com.shopmesh.gateway.filter;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

@Component
public class JwtAuthGlobalFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(JwtAuthGlobalFilter.class);
    public static final String HEADER_USER_ID = "X-User-Id";
    public static final String HEADER_USER_ROLE = "X-User-Role";
    public static final String HEADER_CORRELATION_ID = "X-Correlation-Id";

    private final SecretKey signingKey;
    private final GatewayErrorWriter errorWriter;

    public JwtAuthGlobalFilter(
            @Value("${app.jwt.secret}") String jwtSecret,
            GatewayErrorWriter errorWriter) {
        if (jwtSecret == null || jwtSecret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalArgumentException("JWT_SECRET must be at least 32 bytes");
        }
        this.signingKey = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
        this.errorWriter = errorWriter;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String path = request.getURI().getPath();
        HttpMethod method = request.getMethod();

        String correlationId = request.getHeaders().getFirst(HEADER_CORRELATION_ID);
        if (correlationId == null || correlationId.isBlank()) {
            correlationId = UUID.randomUUID().toString();
        }
        exchange.getResponse().getHeaders().set(HEADER_CORRELATION_ID, correlationId);

        // Strip any client-supplied identity headers so downstream services only trust gateway headers.
        ServerHttpRequest.Builder mutatedBuilder = request.mutate()
                .headers(headers -> {
                    headers.remove(HEADER_USER_ID);
                    headers.remove(HEADER_USER_ROLE);
                })
                .header(HEADER_CORRELATION_ID, correlationId);

        if (isInternalPath(path)) {
            log.warn("Blocked external attempt to internal path {} [correlationId={}]", path, correlationId);
            return errorWriter.writeError(exchange, HttpStatus.FORBIDDEN, "Access to internal endpoints is forbidden");
        }

        if (HttpMethod.OPTIONS.equals(method) || isAuthEndpoint(method, path) || isActuatorPublic(path)) {
            return chain.filter(exchange.mutate().request(mutatedBuilder.build()).build());
        }

        String authHeader = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        boolean isPublic = isPublicCatalogOrSearch(method, path);

        if (authHeader == null || authHeader.isBlank()) {
            if (isPublic) {
                return chain.filter(exchange.mutate().request(mutatedBuilder.build()).build());
            }
            return errorWriter.writeError(exchange, HttpStatus.UNAUTHORIZED, "Missing Authorization header");
        }

        if (!authHeader.startsWith("Bearer ")) {
            if (isPublic) {
                return chain.filter(exchange.mutate().request(mutatedBuilder.build()).build());
            }
            return errorWriter.writeError(exchange, HttpStatus.UNAUTHORIZED, "Invalid Authorization header format");
        }

        String token = authHeader.substring(7).trim();
        if (token.isEmpty()) {
            if (isPublic) {
                return chain.filter(exchange.mutate().request(mutatedBuilder.build()).build());
            }
            return errorWriter.writeError(exchange, HttpStatus.UNAUTHORIZED, "Empty bearer token");
        }

        try {
            Claims claims = Jwts.parser()
                    .verifyWith(signingKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();

            String userId = claims.getSubject();
            String role = claims.get("role", String.class);
            if (userId == null || userId.isBlank() || role == null || role.isBlank()) {
                if (isPublic) {
                    return chain.filter(exchange.mutate().request(mutatedBuilder.build()).build());
                }
                return errorWriter.writeError(exchange, HttpStatus.UNAUTHORIZED, "Token missing required claims");
            }

            ServerHttpRequest authedRequest = mutatedBuilder
                    .header(HEADER_USER_ID, userId)
                    .header(HEADER_USER_ROLE, role)
                    .build();

            return chain.filter(exchange.mutate().request(authedRequest).build());
        } catch (JwtException | IllegalArgumentException ex) {
            log.debug("Rejected invalid JWT on {} [correlationId={}]: {}", path, correlationId, ex.getMessage());
            if (isPublic) {
                return chain.filter(exchange.mutate().request(mutatedBuilder.build()).build());
            }
            return errorWriter.writeError(exchange, HttpStatus.UNAUTHORIZED, "Invalid or expired JWT token");
        }
    }

    private boolean isInternalPath(String path) {
        return "/internal".equals(path) || path.startsWith("/internal/");
    }

    private boolean isAuthEndpoint(HttpMethod method, String path) {
        return HttpMethod.POST.equals(method) &&
                ("/api/auth/login".equals(path) || "/api/auth/register".equals(path));
    }

    private boolean isActuatorPublic(String path) {
        return path.startsWith("/actuator/health") || path.startsWith("/actuator/info");
    }

    private boolean isPublicCatalogOrSearch(HttpMethod method, String path) {
        if (HttpMethod.GET.equals(method) &&
                ("/api/products".equals(path) || path.startsWith("/api/products/"))) {
            return true;
        }
        return HttpMethod.POST.equals(method) && "/api/ai/search".equals(path);
    }

    @Override
    public int getOrder() {
        return -100;
    }
}
