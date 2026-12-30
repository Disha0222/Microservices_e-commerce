package com.shopmesh.user.controller;

import com.shopmesh.user.dto.AddressRequest;
import com.shopmesh.user.dto.AddressResponse;
import com.shopmesh.user.dto.UserResponse;
import com.shopmesh.user.service.AddressService;
import com.shopmesh.user.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/users")
@Tag(name = "Users", description = "Authenticated user profile and shipping address endpoints")
public class UserController {

    private final UserService userService;
    private final AddressService addressService;

    public UserController(UserService userService, AddressService addressService) {
        this.userService = userService;
        this.addressService = addressService;
    }

    @GetMapping("/me")
    @Operation(summary = "Get current authenticated user's profile")
    public ResponseEntity<UserResponse> getMe(Authentication authentication) {
        Long userId = Long.parseLong(authentication.getName());
        return ResponseEntity.ok(userService.getProfile(userId));
    }

    @GetMapping("/me/addresses")
    @Operation(summary = "List shipping addresses for the current authenticated user")
    public ResponseEntity<List<AddressResponse>> getMyAddresses(Authentication authentication) {
        Long userId = Long.parseLong(authentication.getName());
        return ResponseEntity.ok(addressService.listAddresses(userId));
    }

    @PostMapping("/me/addresses")
    @Operation(summary = "Add a shipping address for the current authenticated user")
    public ResponseEntity<AddressResponse> createAddress(
            Authentication authentication,
            @Valid @RequestBody AddressRequest request) {
        Long userId = Long.parseLong(authentication.getName());
        return ResponseEntity.status(HttpStatus.CREATED).body(addressService.createAddress(userId, request));
    }

    @PutMapping("/me/addresses/{addressId}")
    @Operation(summary = "Update one of the current user's shipping addresses")
    public ResponseEntity<AddressResponse> updateAddress(
            Authentication authentication,
            @PathVariable Long addressId,
            @Valid @RequestBody AddressRequest request) {
        Long userId = Long.parseLong(authentication.getName());
        return ResponseEntity.ok(addressService.updateAddress(userId, addressId, request));
    }

    @PutMapping("/me/addresses/{addressId}/default")
    @Operation(summary = "Set one of the current user's shipping addresses as default")
    public ResponseEntity<AddressResponse> setDefaultAddress(
            Authentication authentication,
            @PathVariable Long addressId) {
        Long userId = Long.parseLong(authentication.getName());
        return ResponseEntity.ok(addressService.setDefault(userId, addressId));
    }

    @DeleteMapping("/me/addresses/{addressId}")
    @Operation(summary = "Delete one of the current user's shipping addresses")
    public ResponseEntity<Void> deleteAddress(
            Authentication authentication,
            @PathVariable Long addressId) {
        Long userId = Long.parseLong(authentication.getName());
        addressService.deleteAddress(userId, addressId);
        return ResponseEntity.noContent().build();
    }
}
