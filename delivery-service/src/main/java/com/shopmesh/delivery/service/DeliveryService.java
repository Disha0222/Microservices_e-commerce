package com.shopmesh.delivery.service;

import com.shopmesh.delivery.client.OrderStatusClient;
import com.shopmesh.delivery.dto.CreateDeliveryRequest;
import com.shopmesh.delivery.dto.DeliveryResponse;
import com.shopmesh.delivery.dto.OrderStatusSyncRequest;
import com.shopmesh.delivery.dto.UpdateDeliveryStatusRequest;
import com.shopmesh.delivery.entity.Delivery;
import com.shopmesh.delivery.entity.DeliveryStatus;
import com.shopmesh.delivery.exception.DeliveryNotFoundException;
import com.shopmesh.delivery.exception.InvalidDeliveryStateException;
import com.shopmesh.delivery.repository.DeliveryRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class DeliveryService {

    private static final Logger log = LoggerFactory.getLogger(DeliveryService.class);

    private static final Map<DeliveryStatus, Set<DeliveryStatus>> ALLOWED_TRANSITIONS = new EnumMap<>(DeliveryStatus.class);

    static {
        ALLOWED_TRANSITIONS.put(DeliveryStatus.CONFIRMED, Set.of(DeliveryStatus.PACKED, DeliveryStatus.SHIPPED, DeliveryStatus.CANCELLED));
        ALLOWED_TRANSITIONS.put(DeliveryStatus.PACKED, Set.of(DeliveryStatus.SHIPPED, DeliveryStatus.CANCELLED));
        ALLOWED_TRANSITIONS.put(DeliveryStatus.SHIPPED, Set.of(DeliveryStatus.OUT_FOR_DELIVERY, DeliveryStatus.DELIVERED));
        ALLOWED_TRANSITIONS.put(DeliveryStatus.OUT_FOR_DELIVERY, Set.of(DeliveryStatus.DELIVERED));
        ALLOWED_TRANSITIONS.put(DeliveryStatus.DELIVERED, Set.of());
        ALLOWED_TRANSITIONS.put(DeliveryStatus.CANCELLED, Set.of());
    }

    private final DeliveryRepository deliveryRepository;
    private final OrderStatusClient orderStatusClient;
    private final CircuitBreakerFactory<?, ?> circuitBreakerFactory;

    public DeliveryService(
            DeliveryRepository deliveryRepository,
            OrderStatusClient orderStatusClient,
            CircuitBreakerFactory<?, ?> circuitBreakerFactory) {
        this.deliveryRepository = deliveryRepository;
        this.orderStatusClient = orderStatusClient;
        this.circuitBreakerFactory = circuitBreakerFactory;
    }

    @Transactional
    public DeliveryResponse createDelivery(CreateDeliveryRequest request) {
        var existing = deliveryRepository.findByOrderId(request.orderId());
        if (existing.isPresent()) {
            return DeliveryResponse.from(existing.get());
        }

        String trackingNumber = "SM-" + request.orderId() + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        Delivery delivery = new Delivery(
                request.orderId(),
                request.userId(),
                trackingNumber,
                "ShopMesh Express",
                request.shippingAddress().trim(),
                DeliveryStatus.CONFIRMED,
                LocalDate.now().plusDays(4)
        );
        delivery.addEvent(
                DeliveryStatus.CONFIRMED,
                "Fulfillment Hub",
                "Shipment scheduled and awaiting warehouse packing"
        );

        Delivery saved = deliveryRepository.save(delivery);
        log.info("Created delivery id={} orderId={} tracking={}", saved.getId(), saved.getOrderId(), saved.getTrackingNumber());
        return DeliveryResponse.from(saved);
    }

    @Transactional
    public DeliveryResponse cancelByOrderId(Long orderId) {
        Delivery delivery = deliveryRepository.findByOrderId(orderId)
                .orElseThrow(() -> new DeliveryNotFoundException("Delivery not found for order id: " + orderId));

        if (delivery.getStatus() == DeliveryStatus.CANCELLED) {
            return DeliveryResponse.from(delivery);
        }
        if (!ALLOWED_TRANSITIONS.getOrDefault(delivery.getStatus(), Set.of()).contains(DeliveryStatus.CANCELLED)) {
            throw new InvalidDeliveryStateException("Cannot cancel delivery in status " + delivery.getStatus());
        }

        delivery.setStatus(DeliveryStatus.CANCELLED);
        delivery.addEvent(DeliveryStatus.CANCELLED, "Fulfillment Hub", "Shipment cancelled by customer");
        Delivery saved = deliveryRepository.save(delivery);
        log.info("Cancelled delivery id={} orderId={}", saved.getId(), orderId);
        return DeliveryResponse.from(saved);
    }

    @Transactional
    public DeliveryResponse updateStatus(Long id, UpdateDeliveryStatusRequest request) {
        Delivery delivery = deliveryRepository.findById(id)
                .orElseThrow(() -> new DeliveryNotFoundException("Delivery not found with id: " + id));

        DeliveryStatus next = request.status();
        Set<DeliveryStatus> allowed = ALLOWED_TRANSITIONS.getOrDefault(delivery.getStatus(), Set.of());
        if (!allowed.contains(next)) {
            throw new InvalidDeliveryStateException(
                    "Invalid delivery transition from " + delivery.getStatus() + " to " + next);
        }

        delivery.setStatus(next);
        String location = (request.location() == null || request.location().isBlank())
                ? defaultLocationFor(next)
                : request.location().trim();
        String notes = (request.notes() == null || request.notes().isBlank())
                ? defaultNotesFor(next)
                : request.notes().trim();
        delivery.addEvent(next, location, notes);

        Delivery saved = deliveryRepository.save(delivery);
        log.info("Updated delivery id={} orderId={} status={}", saved.getId(), saved.getOrderId(), next);

        if (next == DeliveryStatus.SHIPPED || next == DeliveryStatus.DELIVERED) {
            syncOrderStatus(saved.getOrderId(), next.name());
        }

        return DeliveryResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public DeliveryResponse getByOrderId(Long orderId, Long requesterId, boolean isAdmin) {
        Delivery delivery = deliveryRepository.findByOrderId(orderId)
                .orElseThrow(() -> new DeliveryNotFoundException("Delivery not found for order id: " + orderId));
        if (!isAdmin && !delivery.getUserId().equals(requesterId)) {
            throw new AccessDeniedException("You do not have access to this delivery");
        }
        return DeliveryResponse.from(delivery);
    }

    @Transactional(readOnly = true)
    public DeliveryResponse getById(Long id, Long requesterId, boolean isAdmin) {
        Delivery delivery = deliveryRepository.findById(id)
                .orElseThrow(() -> new DeliveryNotFoundException("Delivery not found with id: " + id));
        if (!isAdmin && !delivery.getUserId().equals(requesterId)) {
            throw new AccessDeniedException("You do not have access to this delivery");
        }
        return DeliveryResponse.from(delivery);
    }

    @Transactional(readOnly = true)
    public List<DeliveryResponse> listAll(int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 50);
        Page<Delivery> result = deliveryRepository.findAll(
                PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "createdAt")));
        return result.getContent().stream().map(DeliveryResponse::from).toList();
    }

    private void syncOrderStatus(Long orderId, String status) {
        circuitBreakerFactory.create("orderService").run(
                () -> {
                    orderStatusClient.updateOrderStatus(orderId, new OrderStatusSyncRequest(status));
                    return null;
                },
                throwable -> {
                    log.warn("Could not sync orderId={} status={} to order-service: {}",
                            orderId, status, throwable.getMessage());
                    return null;
                }
        );
    }

    private String defaultLocationFor(DeliveryStatus status) {
        return switch (status) {
            case CONFIRMED, PACKED -> "Central Fulfillment Center";
            case SHIPPED -> "Regional Transit Hub";
            case OUT_FOR_DELIVERY -> "Local Delivery Station";
            case DELIVERED -> "Customer Doorstep";
            case CANCELLED -> "Fulfillment Center";
        };
    }

    private String defaultNotesFor(DeliveryStatus status) {
        return switch (status) {
            case CONFIRMED -> "Order confirmed and queued for fulfillment";
            case PACKED -> "Items quality-checked and packed for dispatch";
            case SHIPPED -> "Package dispatched via ShopMesh Express";
            case OUT_FOR_DELIVERY -> "Courier is out for delivery";
            case DELIVERED -> "Package delivered to customer";
            case CANCELLED -> "Shipment cancelled";
        };
    }
}
