package com.shopmesh.order.service;

import com.shopmesh.order.entity.Order;
import com.shopmesh.order.entity.OrderItem;
import com.shopmesh.order.entity.OrderStatus;
import com.shopmesh.order.exception.OrderNotFoundException;
import com.shopmesh.order.repository.OrderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
public class OrderPersistenceService {

    private final OrderRepository orderRepository;

    public OrderPersistenceService(OrderRepository orderRepository) {
        this.orderRepository = orderRepository;
    }

    public record PreparedOrderItem(Long productId, String name, BigDecimal price, int quantity) {}

    @Transactional
    public Order saveCreatedOrder(Long userId, String shippingAddress, BigDecimal total, List<PreparedOrderItem> items) {
        Order order = new Order(userId, OrderStatus.CREATED, total, shippingAddress);
        for (PreparedOrderItem item : items) {
            order.addItem(new OrderItem(item.productId(), item.name(), item.price(), item.quantity()));
        }
        return orderRepository.save(order);
    }

    @Transactional
    public Order updateStatus(Long orderId, OrderStatus status, String trackingNumber) {
        Order order = orderRepository.findWithItemsById(orderId)
                .orElseThrow(() -> new OrderNotFoundException("Order not found with id: " + orderId));
        order.setStatus(status);
        if (trackingNumber != null && !trackingNumber.isBlank()) {
            order.setTrackingNumber(trackingNumber);
        }
        return orderRepository.save(order);
    }
}
