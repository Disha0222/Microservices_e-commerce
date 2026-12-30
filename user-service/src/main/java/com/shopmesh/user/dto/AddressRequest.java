package com.shopmesh.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record AddressRequest(
        @Size(max = 40, message = "Label must be at most 40 characters")
        String label,

        @NotBlank(message = "Recipient full name is required")
        @Size(min = 2, max = 120, message = "Recipient full name must be 2 to 120 characters")
        String fullName,

        @NotBlank(message = "Phone number is required")
        @Pattern(regexp = "^[+]?[0-9\\s-]{7,15}$", message = "Enter a valid phone number (7-15 digits)")
        String phone,

        @NotBlank(message = "House / flat / street address is required")
        @Size(min = 5, max = 200, message = "Street address must be 5 to 200 characters")
        String addressLine1,

        @Size(max = 150, message = "Landmark / area must be at most 150 characters")
        String addressLine2,

        @NotBlank(message = "City is required")
        @Size(min = 2, max = 80, message = "City must be 2 to 80 characters")
        String city,

        @NotBlank(message = "State is required")
        @Size(min = 2, max = 80, message = "State must be 2 to 80 characters")
        String state,

        @NotBlank(message = "Postal / PIN code is required")
        @Pattern(regexp = "^[A-Za-z0-9\\s-]{4,12}$", message = "Enter a valid postal / PIN code")
        String postalCode,

        @NotBlank(message = "Country is required")
        @Size(min = 2, max = 80, message = "Country must be 2 to 80 characters")
        String country,

        boolean isDefault
) {
}

