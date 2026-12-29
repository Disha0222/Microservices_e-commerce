package com.shopmesh.user.dto;

import com.shopmesh.user.entity.Role;
import com.shopmesh.user.entity.User;

import java.time.Instant;

public record UserResponse(
        Long id,
        String email,
        String name,
        Role role,
        Instant createdAt
) {
    public static UserResponse from(User user) {
        return new UserResponse(
                user.getId(),
                user.getEmail(),
                user.getName(),
                user.getRole(),
                user.getCreatedAt()
        );
    }
}
