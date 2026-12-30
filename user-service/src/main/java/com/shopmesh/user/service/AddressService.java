package com.shopmesh.user.service;

import com.shopmesh.user.dto.AddressRequest;
import com.shopmesh.user.dto.AddressResponse;
import com.shopmesh.user.entity.UserAddress;
import com.shopmesh.user.exception.AddressNotFoundException;
import com.shopmesh.user.exception.UserNotFoundException;
import com.shopmesh.user.repository.UserAddressRepository;
import com.shopmesh.user.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class AddressService {

    private static final Logger log = LoggerFactory.getLogger(AddressService.class);

    private final UserAddressRepository addressRepository;
    private final UserRepository userRepository;

    public AddressService(UserAddressRepository addressRepository, UserRepository userRepository) {
        this.addressRepository = addressRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public List<AddressResponse> listAddresses(Long userId) {
        ensureUserExists(userId);
        return addressRepository.findByUserIdOrderByDefaultAddressDescIdDesc(userId).stream()
                .map(AddressResponse::from)
                .toList();
    }

    @Transactional
    public AddressResponse createAddress(Long userId, AddressRequest request) {
        ensureUserExists(userId);
        boolean shouldSetDefault = request.isDefault() || addressRepository.countByUserId(userId) == 0;
        if (shouldSetDefault) {
            addressRepository.clearDefaultForUser(userId);
        }

        UserAddress address = new UserAddress();
        address.setUserId(userId);
        applyRequest(address, request, shouldSetDefault);

        UserAddress saved = addressRepository.save(address);
        log.info("Created shipping address id={} userId={}", saved.getId(), userId);
        return AddressResponse.from(saved);
    }

    @Transactional
    public AddressResponse updateAddress(Long userId, Long addressId, AddressRequest request) {
        UserAddress existing = addressRepository.findByIdAndUserId(addressId, userId)
                .orElseThrow(() -> new AddressNotFoundException("Shipping address not found"));

        boolean shouldSetDefault = request.isDefault() || existing.isDefaultAddress();
        if (request.isDefault() && !existing.isDefaultAddress()) {
            addressRepository.clearDefaultForUser(userId);
        }

        applyRequest(existing, request, shouldSetDefault);
        UserAddress saved = addressRepository.save(existing);
        log.info("Updated shipping address id={} userId={}", saved.getId(), userId);
        return AddressResponse.from(saved);
    }

    @Transactional
    public AddressResponse setDefault(Long userId, Long addressId) {
        UserAddress existing = addressRepository.findByIdAndUserId(addressId, userId)
                .orElseThrow(() -> new AddressNotFoundException("Shipping address not found"));

        addressRepository.clearDefaultForUser(userId);
        existing.setDefaultAddress(true);
        return AddressResponse.from(addressRepository.save(existing));
    }

    @Transactional
    public void deleteAddress(Long userId, Long addressId) {
        UserAddress existing = addressRepository.findByIdAndUserId(addressId, userId)
                .orElseThrow(() -> new AddressNotFoundException("Shipping address not found"));

        boolean wasDefault = existing.isDefaultAddress();
        addressRepository.delete(existing);
        log.info("Deleted shipping address id={} userId={}", addressId, userId);

        if (wasDefault) {
            addressRepository.findByUserIdOrderByDefaultAddressDescIdDesc(userId).stream()
                    .findFirst()
                    .ifPresent(next -> {
                        next.setDefaultAddress(true);
                        addressRepository.save(next);
                    });
        }
    }

    private void ensureUserExists(Long userId) {
        if (!userRepository.existsById(userId)) {
            throw new UserNotFoundException("User not found");
        }
    }

    private void applyRequest(UserAddress target, AddressRequest request, boolean isDefault) {
        String label = (request.label() == null || request.label().isBlank()) ? "Home" : request.label().trim();
        String line2 = (request.addressLine2() == null || request.addressLine2().isBlank())
                ? null
                : request.addressLine2().trim();

        target.setLabel(label);
        target.setFullName(request.fullName().trim());
        target.setPhone(request.phone().trim());
        target.setAddressLine1(request.addressLine1().trim());
        target.setAddressLine2(line2);
        target.setCity(request.city().trim());
        target.setState(request.state().trim());
        target.setPostalCode(request.postalCode().trim());
        target.setCountry(request.country().trim());
        target.setDefaultAddress(isDefault);
    }
}
