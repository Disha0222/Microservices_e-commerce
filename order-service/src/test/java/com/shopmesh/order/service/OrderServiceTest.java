package com.shopmesh.order.service;

import com.shopmesh.order.client.DeliveryClient;
import com.shopmesh.order.client.PaymentClient;
import com.shopmesh.order.client.ProductClient;
import com.shopmesh.order.dto.CreateOrderRequest;
import com.shopmesh.order.dto.CreateOrderRequest.OrderItemRequest;
import com.shopmesh.order.dto.ExternalDtos.DeliveryResponse;
import com.shopmesh.order.dto.ExternalDtos.PaymentResponse;
import com.shopmesh.order.dto.ExternalDtos.ProductSummary;
import com.shopmesh.order.dto.ExternalDtos.StockAdjustmentRequest;
import com.shopmesh.order.dto.OrderResponse;
import com.shopmesh.order.entity.Order;
import com.shopmesh.order.entity.OrderStatus;
import com.shopmesh.order.exception.DownstreamUnavailableException;
import com.shopmesh.order.exception.InsufficientStockException;
import com.shopmesh.order.exception.PaymentFailedException;
import com.shopmesh.order.repository.OrderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cloud.client.circuitbreaker.CircuitBreaker;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private OrderPersistenceService persistenceService;

    @Mock
    private ProductClient productClient;

    @Mock
    private PaymentClient paymentClient;

    @Mock
    private DeliveryClient deliveryClient;

    @Mock
    private CircuitBreakerFactory<?, ?> circuitBreakerFactory;

    @Mock
    private CircuitBreaker circuitBreaker;

    private OrderService orderService;

    @BeforeEach
    void setUp() {
        lenient().when(circuitBreakerFactory.create(anyString())).thenReturn(circuitBreaker);
        lenient().when(circuitBreaker.run(any(Supplier.class), any(Function.class))).thenAnswer(inv -> {
            Supplier<?> supplier = inv.getArgument(0);
            Function<Throwable, ?> fallback = inv.getArgument(1);
            try {
                return supplier.get();
            } catch (Throwable ex) {
                return fallback.apply(ex);
            }
        });
        orderService = new OrderService(
                orderRepository,
                persistenceService,
                productClient,
                paymentClient,
                deliveryClient,
                circuitBreakerFactory
        );
    }

    @Test
    void createOrderSuccessReservesPaysAndSchedulesDelivery() {
        ProductSummary shoes = new ProductSummary(1L, "Black Shoes", "Running", new BigDecimal("1799.00"), 10, "Footwear", true);
        when(productClient.getProduct(1L)).thenReturn(shoes);
        when(productClient.adjustStock(eq(1L), any(StockAdjustmentRequest.class))).thenReturn(shoes);

        Order created = new Order(7L, OrderStatus.CREATED, new BigDecimal("3598.00"), "Pune");
        created.setId(50L);
        Order paid = new Order(7L, OrderStatus.PAID, new BigDecimal("3598.00"), "Pune");
        paid.setId(50L);
        Order confirmed = new Order(7L, OrderStatus.CONFIRMED, new BigDecimal("3598.00"), "Pune");
        confirmed.setId(50L);
        confirmed.setTrackingNumber("SM-50-XYZ");

        when(persistenceService.saveCreatedOrder(eq(7L), eq("Pune"), eq(new BigDecimal("3598.00")), any()))
                .thenReturn(created);
        when(paymentClient.processPayment(any())).thenReturn(
                new PaymentResponse(1L, 50L, 7L, new BigDecimal("3598.00"), "CARD_DEMO", "SUCCEEDED", "TXN-1", null, null, null, null));
        when(persistenceService.updateStatus(50L, OrderStatus.PAID, null)).thenReturn(paid);
        when(deliveryClient.createDelivery(any())).thenReturn(new DeliveryResponse(1L, 50L, "SM-50-XYZ", "CONFIRMED"));
        when(persistenceService.updateStatus(50L, OrderStatus.CONFIRMED, "SM-50-XYZ")).thenReturn(confirmed);

        OrderResponse response = orderService.createOrder(7L,
                new CreateOrderRequest(List.of(new OrderItemRequest(1L, 2)), "Pune", false));

        assertThat(response.status()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(response.trackingNumber()).isEqualTo("SM-50-XYZ");
        verify(productClient).adjustStock(1L, new StockAdjustmentRequest(-2));
    }

    @Test
    void createOrderOutOfStockThrowsWithoutSavingOrder() {
        ProductSummary shoes = new ProductSummary(1L, "Black Shoes", "Running", new BigDecimal("1799.00"), 1, "Footwear", true);
        when(productClient.getProduct(1L)).thenReturn(shoes);

        assertThatThrownBy(() -> orderService.createOrder(7L,
                new CreateOrderRequest(List.of(new OrderItemRequest(1L, 3)), "Pune", false)))
                .isInstanceOf(InsufficientStockException.class);

        verify(persistenceService, never()).saveCreatedOrder(any(), any(), any(), any());
    }

    @Test
    void forcedPaymentFailureRestoresReservedStockAndMarksFailed() {
        ProductSummary shoes = new ProductSummary(1L, "Black Shoes", "Running", new BigDecimal("1799.00"), 10, "Footwear", true);
        when(productClient.getProduct(1L)).thenReturn(shoes);
        when(productClient.adjustStock(eq(1L), any(StockAdjustmentRequest.class))).thenReturn(shoes);

        Order created = new Order(7L, OrderStatus.CREATED, new BigDecimal("1799.00"), "Pune");
        created.setId(55L);
        when(persistenceService.saveCreatedOrder(eq(7L), eq("Pune"), eq(new BigDecimal("1799.00")), any()))
                .thenReturn(created);
        when(paymentClient.processPayment(any())).thenReturn(
                new PaymentResponse(2L, 55L, 7L, new BigDecimal("1799.00"), "CARD_DEMO", "FAILED", "TXN-2", null, null, null, "Declined"));

        assertThatThrownBy(() -> orderService.createOrder(7L,
                new CreateOrderRequest(List.of(new OrderItemRequest(1L, 1)), "Pune", true)))
                .isInstanceOf(PaymentFailedException.class);

        ArgumentCaptor<StockAdjustmentRequest> captor = ArgumentCaptor.forClass(StockAdjustmentRequest.class);
        verify(productClient, org.mockito.Mockito.times(2)).adjustStock(eq(1L), captor.capture());
        assertThat(captor.getAllValues().get(0).delta()).isEqualTo(-1);
        assertThat(captor.getAllValues().get(1).delta()).isEqualTo(1);
        verify(persistenceService).updateStatus(55L, OrderStatus.FAILED, null);
    }

    @Test
    void productServiceDownThrows503Unavailable() {
        when(productClient.getProduct(1L)).thenThrow(new RuntimeException("Connection refused"));

        assertThatThrownBy(() -> orderService.createOrder(7L,
                new CreateOrderRequest(List.of(new OrderItemRequest(1L, 1)), "Pune", false)))
                .isInstanceOf(DownstreamUnavailableException.class);
    }

    @Test
    void createOrderCodPendingSkipsPaidAndConfirmsDelivery() {
        ProductSummary shoes = new ProductSummary(1L, "Black Shoes", "Running", new BigDecimal("1799.00"), 10, "Footwear", true);
        when(productClient.getProduct(1L)).thenReturn(shoes);
        when(productClient.adjustStock(eq(1L), any(StockAdjustmentRequest.class))).thenReturn(shoes);

        Order created = new Order(7L, OrderStatus.CREATED, new BigDecimal("1799.00"), "Pune");
        created.setId(60L);
        Order confirmed = new Order(7L, OrderStatus.CONFIRMED, new BigDecimal("1799.00"), "Pune");
        confirmed.setId(60L);
        confirmed.setTrackingNumber("SM-60-COD");

        when(persistenceService.saveCreatedOrder(eq(7L), eq("Pune"), eq(new BigDecimal("1799.00")), any()))
                .thenReturn(created);
        when(paymentClient.processPayment(any())).thenReturn(
                new PaymentResponse(3L, 60L, 7L, new BigDecimal("1799.00"), "COD", "PENDING", "COD-123", null, null, null, null));
        when(deliveryClient.createDelivery(any())).thenReturn(new DeliveryResponse(3L, 60L, "SM-60-COD", "CONFIRMED"));
        when(persistenceService.updateStatus(60L, OrderStatus.CONFIRMED, "SM-60-COD")).thenReturn(confirmed);

        OrderResponse response = orderService.createOrder(7L,
                new CreateOrderRequest(List.of(new OrderItemRequest(1L, 1)), "Pune", false, "COD", null, null, null));

        assertThat(response.status()).isEqualTo(OrderStatus.CONFIRMED);
        verify(persistenceService, never()).updateStatus(60L, OrderStatus.PAID, null);
    }

    @Test
    void readingAnotherUsersOrderThrowsAccessDenied() {
        Order order = new Order(7L, OrderStatus.CONFIRMED, new BigDecimal("1799.00"), "Pune");
        order.setId(88L);
        when(orderRepository.findWithItemsById(88L)).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> orderService.getOrder(88L, 999L, false))
                .isInstanceOf(AccessDeniedException.class);
    }
}
