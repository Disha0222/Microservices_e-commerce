package com.shopmesh.order.service;

import com.shopmesh.order.client.DeliveryClient;
import com.shopmesh.order.client.PaymentClient;
import com.shopmesh.order.client.ProductClient;
import com.shopmesh.order.dto.CreateOrderRequest;
import com.shopmesh.order.dto.ExternalDtos.CreateDeliveryRequest;
import com.shopmesh.order.dto.ExternalDtos.DeliveryResponse;
import com.shopmesh.order.dto.ExternalDtos.PaymentRequest;
import com.shopmesh.order.dto.ExternalDtos.PaymentResponse;
import com.shopmesh.order.dto.ExternalDtos.ProductSummary;
import com.shopmesh.order.dto.ExternalDtos.StockAdjustmentRequest;
import com.shopmesh.order.dto.OrderResponse;
import com.shopmesh.order.entity.Order;
import com.shopmesh.order.entity.OrderItem;
import com.shopmesh.order.entity.OrderStatus;
import com.shopmesh.order.exception.DownstreamUnavailableException;
import com.shopmesh.order.exception.InsufficientStockException;
import com.shopmesh.order.exception.InvalidOrderStateException;
import com.shopmesh.order.exception.OrderNotFoundException;
import com.shopmesh.order.exception.PaymentFailedException;
import com.shopmesh.order.exception.ProductNotFoundException;
import com.shopmesh.order.repository.OrderRepository;
import com.shopmesh.order.service.OrderPersistenceService.PreparedOrderItem;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);
    private static final String DEFAULT_SHIPPING_ADDRESS = "Default Customer Delivery Address";

    private final OrderRepository orderRepository;
    private final OrderPersistenceService persistenceService;
    private final ProductClient productClient;
    private final PaymentClient paymentClient;
    private final DeliveryClient deliveryClient;
    private final CircuitBreakerFactory<?, ?> circuitBreakerFactory;

    public OrderService(
            OrderRepository orderRepository,
            OrderPersistenceService persistenceService,
            ProductClient productClient,
            PaymentClient paymentClient,
            DeliveryClient deliveryClient,
            CircuitBreakerFactory<?, ?> circuitBreakerFactory) {
        this.orderRepository = orderRepository;
        this.persistenceService = persistenceService;
        this.productClient = productClient;
        this.paymentClient = paymentClient;
        this.deliveryClient = deliveryClient;
        this.circuitBreakerFactory = circuitBreakerFactory;
    }

    public OrderResponse createOrder(Long userId, CreateOrderRequest request) {
        Map<Long, Integer> requestedQuantities = consolidateQuantities(request.items());
        List<PreparedOrderItem> preparedItems = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;

        for (Map.Entry<Long, Integer> entry : requestedQuantities.entrySet()) {
            ProductSummary product = fetchProduct(entry.getKey());
            if (!product.active()) {
                throw new ProductNotFoundException("Product is unavailable: " + product.name());
            }
            if (product.stock() < entry.getValue()) {
                throw new InsufficientStockException(
                        "Insufficient stock for product " + product.name() + " (available: " + product.stock() + ")");
            }
            BigDecimal lineTotal = product.price().multiply(BigDecimal.valueOf(entry.getValue()));
            total = total.add(lineTotal);
            preparedItems.add(new PreparedOrderItem(product.id(), product.name(), product.price(), entry.getValue()));
        }

        List<PreparedOrderItem> reservedItems = new ArrayList<>();
        try {
            for (PreparedOrderItem item : preparedItems) {
                adjustStock(item.productId(), -item.quantity());
                reservedItems.add(item);
            }
        } catch (RuntimeException ex) {
            releaseReservedStock(reservedItems);
            throw ex;
        }

        String shippingAddress = (request.shippingAddress() == null || request.shippingAddress().isBlank())
                ? DEFAULT_SHIPPING_ADDRESS
                : request.shippingAddress().trim();
        Order order = persistenceService.saveCreatedOrder(userId, shippingAddress, total, preparedItems);

        PaymentResponse paymentResponse;
        try {
            paymentResponse = processPayment(new PaymentRequest(
                    order.getId(),
                    userId,
                    total,
                    request.shouldSimulatePaymentFailure(),
                    request.paymentMethod(),
                    request.upiId(),
                    request.utrReference(),
                    request.paymentTransactionRef()));
        } catch (RuntimeException ex) {
            releaseReservedStock(reservedItems);
            persistenceService.updateStatus(order.getId(), OrderStatus.FAILED, null);
            throw ex;
        }

        boolean succeeded = paymentResponse != null && "SUCCEEDED".equalsIgnoreCase(paymentResponse.status());
        boolean codPending = paymentResponse != null
                && "COD".equalsIgnoreCase(request.paymentMethod())
                && "PENDING".equalsIgnoreCase(paymentResponse.status());

        if (!succeeded && !codPending) {
            releaseReservedStock(reservedItems);
            persistenceService.updateStatus(order.getId(), OrderStatus.FAILED, null);
            String reason = (paymentResponse != null && paymentResponse.failureReason() != null)
                    ? paymentResponse.failureReason()
                    : "Payment declined";
            throw new PaymentFailedException(
                    "Payment failed for order " + order.getId() + ": " + reason + ". Reserved stock has been restored.");
        }

        if (succeeded) {
            order = persistenceService.updateStatus(order.getId(), OrderStatus.PAID, null);
        }
        DeliveryResponse delivery = createDeliverySafely(order.getId(), userId, shippingAddress);
        if (delivery != null) {
            order = persistenceService.updateStatus(order.getId(), OrderStatus.CONFIRMED, delivery.trackingNumber());
        }

        log.info("Order completed orderId={} userId={} status={} tracking={}",
                order.getId(), userId, order.getStatus(), order.getTrackingNumber());
        return OrderResponse.from(order);
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> getMyOrders(Long userId) {
        return orderRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(OrderResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public OrderResponse getOrder(Long orderId, Long requesterId, boolean isAdmin) {
        Order order = orderRepository.findWithItemsById(orderId)
                .orElseThrow(() -> new OrderNotFoundException("Order not found with id: " + orderId));
        if (!isAdmin && !order.getUserId().equals(requesterId)) {
            throw new AccessDeniedException("You do not have permission to view this order");
        }
        return OrderResponse.from(order);
    }

    public OrderResponse cancelOrder(Long orderId, Long requesterId) {
        Order order = orderRepository.findWithItemsById(orderId)
                .orElseThrow(() -> new OrderNotFoundException("Order not found with id: " + orderId));

        if (!order.getUserId().equals(requesterId)) {
            throw new AccessDeniedException("Only the order owner can cancel this order");
        }
        if (order.getStatus() == OrderStatus.CANCELLED) {
            return OrderResponse.from(order);
        }
        if (order.getStatus() != OrderStatus.CREATED
                && order.getStatus() != OrderStatus.PAID
                && order.getStatus() != OrderStatus.CONFIRMED) {
            throw new InvalidOrderStateException("Cannot cancel order in status " + order.getStatus());
        }

        List<PreparedOrderItem> itemsToRelease = order.getItems().stream()
                .map(i -> new PreparedOrderItem(i.getProductId(), i.getNameSnapshot(), i.getPriceSnapshot(), i.getQuantity()))
                .toList();
        releaseReservedStock(itemsToRelease);

        if (order.getStatus() == OrderStatus.PAID || order.getStatus() == OrderStatus.CONFIRMED) {
            refundSafely(order.getId());
            cancelDeliverySafely(order.getId());
        }

        Order updated = persistenceService.updateStatus(order.getId(), OrderStatus.CANCELLED, null);
        log.info("Cancelled orderId={} by userId={}", orderId, requesterId);
        return OrderResponse.from(updated);
    }

    @Transactional
    public OrderResponse syncStatusFromDelivery(Long orderId, String nextStatus) {
        OrderStatus parsed = OrderStatus.valueOf(nextStatus.trim().toUpperCase());
        if (parsed != OrderStatus.SHIPPED && parsed != OrderStatus.DELIVERED) {
            throw new InvalidOrderStateException("Unsupported delivery sync status: " + nextStatus);
        }
        Order updated = persistenceService.updateStatus(orderId, parsed, null);
        log.info("Synchronized orderId={} status={} from delivery-service", orderId, parsed);
        return OrderResponse.from(updated);
    }

    private Map<Long, Integer> consolidateQuantities(List<CreateOrderRequest.OrderItemRequest> items) {
        Map<Long, Integer> consolidated = new LinkedHashMap<>();
        for (CreateOrderRequest.OrderItemRequest item : items) {
            consolidated.merge(item.productId(), item.quantity(), Integer::sum);
        }
        return consolidated;
    }

    private ProductSummary fetchProduct(Long productId) {
        return circuitBreakerFactory.create("productService").run(
                () -> productClient.getProduct(productId),
                throwable -> rethrowBusinessOrUnavailable("product-service", throwable)
        );
    }

    private void adjustStock(Long productId, int delta) {
        circuitBreakerFactory.create("productService").run(
                () -> productClient.adjustStock(productId, new StockAdjustmentRequest(delta)),
                throwable -> rethrowBusinessOrUnavailable("product-service", throwable)
        );
    }

    private PaymentResponse processPayment(PaymentRequest request) {
        return circuitBreakerFactory.create("paymentService").run(
                () -> paymentClient.processPayment(request),
                throwable -> rethrowBusinessOrUnavailable("payment-service", throwable)
        );
    }

    private DeliveryResponse createDeliverySafely(Long orderId, Long userId, String shippingAddress) {
        return circuitBreakerFactory.create("deliveryService").run(
                () -> deliveryClient.createDelivery(new CreateDeliveryRequest(orderId, userId, shippingAddress)),
                throwable -> {
                    log.warn("delivery-service unavailable while creating shipment for orderId={}: {}",
                            orderId, throwable.getMessage());
                    return null;
                }
        );
    }

    private void refundSafely(Long orderId) {
        circuitBreakerFactory.create("paymentService").run(
                () -> paymentClient.refundPayment(orderId),
                throwable -> {
                    log.warn("Failed to refund payment during cancel for orderId={}: {}", orderId, throwable.getMessage());
                    return null;
                }
        );
    }

    private void cancelDeliverySafely(Long orderId) {
        circuitBreakerFactory.create("deliveryService").run(
                () -> deliveryClient.cancelDelivery(orderId),
                throwable -> {
                    log.warn("Failed to cancel delivery for orderId={}: {}", orderId, throwable.getMessage());
                    return null;
                }
        );
    }

    private void releaseReservedStock(List<PreparedOrderItem> reservedItems) {
        for (PreparedOrderItem item : reservedItems) {
            try {
                productClient.adjustStock(item.productId(), new StockAdjustmentRequest(item.quantity()));
            } catch (Exception ex) {
                log.error("Compensation failed while releasing {} units for productId={}: {}",
                        item.quantity(), item.productId(), ex.getMessage());
            }
        }
    }

    private <T> T rethrowBusinessOrUnavailable(String serviceName, Throwable throwable) {
        if (throwable instanceof ProductNotFoundException
                || throwable instanceof InsufficientStockException
                || throwable instanceof IllegalArgumentException) {
            throw (RuntimeException) throwable;
        }
        throw new DownstreamUnavailableException(
                serviceName + " is temporarily unavailable. Please try again shortly.", throwable);
    }
}
