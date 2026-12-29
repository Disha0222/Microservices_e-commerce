package com.shopmesh.delivery.service;

import com.shopmesh.delivery.client.OrderStatusClient;
import com.shopmesh.delivery.dto.CreateDeliveryRequest;
import com.shopmesh.delivery.dto.DeliveryResponse;
import com.shopmesh.delivery.dto.UpdateDeliveryStatusRequest;
import com.shopmesh.delivery.entity.Delivery;
import com.shopmesh.delivery.entity.DeliveryStatus;
import com.shopmesh.delivery.exception.InvalidDeliveryStateException;
import com.shopmesh.delivery.repository.DeliveryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cloud.client.circuitbreaker.CircuitBreaker;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;

import java.time.LocalDate;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DeliveryServiceTest {

    @Mock
    private DeliveryRepository deliveryRepository;

    @Mock
    private OrderStatusClient orderStatusClient;

    @Mock
    private CircuitBreakerFactory<?, ?> circuitBreakerFactory;

    @Mock
    private CircuitBreaker circuitBreaker;

    private DeliveryService deliveryService;

    @BeforeEach
    void setUp() {
        lenient().when(circuitBreakerFactory.create(anyString())).thenReturn(circuitBreaker);
        lenient().when(circuitBreaker.run(any(Supplier.class), any(Function.class))).thenAnswer(inv -> {
            Supplier<?> supplier = inv.getArgument(0);
            return supplier.get();
        });
        deliveryService = new DeliveryService(deliveryRepository, orderStatusClient, circuitBreakerFactory);
    }

    @Test
    void createDeliveryCreatesConfirmedShipment() {
        when(deliveryRepository.findByOrderId(100L)).thenReturn(Optional.empty());
        when(deliveryRepository.save(any(Delivery.class))).thenAnswer(inv -> {
            Delivery d = inv.getArgument(0);
            d.setId(1L);
            return d;
        });

        DeliveryResponse response = deliveryService.createDelivery(
                new CreateDeliveryRequest(100L, 5L, "MG Road, Pune"));

        assertThat(response.status()).isEqualTo(DeliveryStatus.CONFIRMED);
        assertThat(response.trackingNumber()).startsWith("SM-100-");
        assertThat(response.events()).hasSize(1);
    }

    @Test
    void updateStatusToDeliveredSyncsOrderService() {
        Delivery delivery = new Delivery(
                100L, 5L, "SM-100-ABC", "ShopMesh Express", "Pune",
                DeliveryStatus.OUT_FOR_DELIVERY, LocalDate.now().plusDays(1));
        delivery.setId(1L);
        when(deliveryRepository.findById(1L)).thenReturn(Optional.of(delivery));
        when(deliveryRepository.save(any(Delivery.class))).thenAnswer(inv -> inv.getArgument(0));

        DeliveryResponse response = deliveryService.updateStatus(
                1L, new UpdateDeliveryStatusRequest(DeliveryStatus.DELIVERED, "Doorstep", "Signed"));

        assertThat(response.status()).isEqualTo(DeliveryStatus.DELIVERED);
        verify(orderStatusClient).updateOrderStatus(any(), any());
    }

    @Test
    void invalidTransitionThrowsConflict() {
        Delivery delivery = new Delivery(
                100L, 5L, "SM-100-ABC", "ShopMesh Express", "Pune",
                DeliveryStatus.DELIVERED, LocalDate.now());
        delivery.setId(1L);
        when(deliveryRepository.findById(1L)).thenReturn(Optional.of(delivery));

        assertThatThrownBy(() -> deliveryService.updateStatus(
                1L, new UpdateDeliveryStatusRequest(DeliveryStatus.CANCELLED, null, null)))
                .isInstanceOf(InvalidDeliveryStateException.class);
    }
}
