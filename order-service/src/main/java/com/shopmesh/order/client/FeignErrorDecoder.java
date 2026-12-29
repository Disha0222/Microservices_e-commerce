package com.shopmesh.order.client;

import com.shopmesh.order.exception.InsufficientStockException;
import com.shopmesh.order.exception.ProductNotFoundException;
import feign.Response;
import feign.codec.ErrorDecoder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

public class FeignErrorDecoder implements ErrorDecoder {

    private final ErrorDecoder defaultDecoder = new Default();
    private final ObjectMapper objectMapper;

    public FeignErrorDecoder(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public Exception decode(String methodKey, Response response) {
        String message = extractMessage(response);
        return switch (response.status()) {
            case 400 -> new IllegalArgumentException(message != null ? message : "Bad downstream request");
            case 404 -> new ProductNotFoundException(message != null ? message : "Downstream resource not found");
            case 409 -> new InsufficientStockException(message != null ? message : "Conflict in downstream service");
            default -> defaultDecoder.decode(methodKey, response);
        };
    }

    private String extractMessage(Response response) {
        if (response.body() == null) {
            return null;
        }
        try (InputStream is = response.body().asInputStream()) {
            String raw = new String(is.readAllBytes(), StandardCharsets.UTF_8);
            if (raw.isBlank()) {
                return null;
            }
            JsonNode node = objectMapper.readTree(raw);
            if (node.has("message") && !node.get("message").isNull()) {
                return node.get("message").asText();
            }
            return raw;
        } catch (Exception ignored) {
            return null;
        }
    }
}
