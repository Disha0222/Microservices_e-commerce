package com.shopmesh.user.dto;

import com.shopmesh.user.entity.UserAddress;

import java.time.Instant;

public record AddressResponse(
        Long id,
        String label,
        String fullName,
        String phone,
        String addressLine1,
        String addressLine2,
        String city,
        String state,
        String postalCode,
        String country,
        boolean isDefault,
        String formattedAddress,
        Instant createdAt
) {
    public static AddressResponse from(UserAddress address) {
        return new AddressResponse(
                address.getId(),
                address.getLabel(),
                address.getFullName(),
                address.getPhone(),
                address.getAddressLine1(),
                address.getAddressLine2(),
                address.getCity(),
                address.getState(),
                address.getPostalCode(),
                address.getCountry(),
                address.isDefaultAddress(),
                address.formatFullAddress(),
                address.getCreatedAt()
        );
    }
}

