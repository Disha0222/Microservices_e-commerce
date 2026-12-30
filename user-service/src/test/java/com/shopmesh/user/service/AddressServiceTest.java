package com.shopmesh.user.service;

import com.shopmesh.user.dto.AddressRequest;
import com.shopmesh.user.dto.AddressResponse;
import com.shopmesh.user.entity.UserAddress;
import com.shopmesh.user.exception.AddressNotFoundException;
import com.shopmesh.user.repository.UserAddressRepository;
import com.shopmesh.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AddressServiceTest {

    @Mock
    private UserAddressRepository addressRepository;

    @Mock
    private UserRepository userRepository;

    private AddressService addressService;

    @BeforeEach
    void setUp() {
        addressService = new AddressService(addressRepository, userRepository);
    }

    @Test
    void firstCreatedAddressBecomesDefaultAutomatically() {
        when(userRepository.existsById(7L)).thenReturn(true);
        when(addressRepository.countByUserId(7L)).thenReturn(0L);
        when(addressRepository.save(any(UserAddress.class))).thenAnswer(inv -> {
            UserAddress a = inv.getArgument(0);
            a.setId(10L);
            return a;
        });

        AddressResponse response = addressService.createAddress(7L, new AddressRequest(
                "", "Disha Kukade", "9876543210", "Flat 204, Baner", "",
                "Pune", "Maharashtra", "411045", "India", false));

        assertThat(response.id()).isEqualTo(10L);
        assertThat(response.label()).isEqualTo("Home");
        assertThat(response.isDefault()).isTrue();
        assertThat(response.formattedAddress()).contains("Disha Kukade", "Pune", "411045");
        verify(addressRepository).clearDefaultForUser(7L);
    }

    @Test
    void deletingDefaultPromotesRemainingAddress() {
        UserAddress primary = new UserAddress();
        primary.setId(1L);
        primary.setUserId(7L);
        primary.setDefaultAddress(true);

        UserAddress backup = new UserAddress();
        backup.setId(2L);
        backup.setUserId(7L);
        backup.setDefaultAddress(false);

        when(addressRepository.findByIdAndUserId(1L, 7L)).thenReturn(Optional.of(primary));
        when(addressRepository.findByUserIdOrderByDefaultAddressDescIdDesc(7L)).thenReturn(List.of(backup));

        addressService.deleteAddress(7L, 1L);

        verify(addressRepository).delete(primary);
        assertThat(backup.isDefaultAddress()).isTrue();
        verify(addressRepository).save(backup);
    }

    @Test
    void accessingAnotherUsersAddressThrowsNotFound() {
        when(addressRepository.findByIdAndUserId(99L, 7L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> addressService.setDefault(7L, 99L))
                .isInstanceOf(AddressNotFoundException.class);
    }
}
