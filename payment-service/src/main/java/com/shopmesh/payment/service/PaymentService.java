package com.shopmesh.payment.service;

import com.shopmesh.payment.dto.PaymentRequest;
import com.shopmesh.payment.dto.PaymentResponse;
import com.shopmesh.payment.entity.Payment;
import com.shopmesh.payment.entity.PaymentStatus;
import com.shopmesh.payment.exception.PaymentNotFoundException;
import com.shopmesh.payment.repository.PaymentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final PaymentRepository paymentRepository;

    public PaymentService(PaymentRepository paymentRepository) {
        this.paymentRepository = paymentRepository;
    }

    @Transactional
    public PaymentResponse processPayment(PaymentRequest request) {
        var existing = paymentRepository.findByOrderId(request.orderId());
        if (existing.isPresent()) {
            return PaymentResponse.from(existing.get());
        }

        String txnRef = "TXN-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase();
        boolean failed = request.shouldSimulateFailure();
        PaymentStatus status = failed ? PaymentStatus.FAILED : PaymentStatus.SUCCEEDED;
        String failureReason = failed ? "Payment declined by mock processor" : null;

        Payment payment = new Payment(
                request.orderId(),
                request.userId(),
                request.amount(),
                status,
                txnRef,
                failureReason
        );
        Payment saved = paymentRepository.save(payment);
        log.info("Processed mock payment orderId={} amount={} status={} ref={}",
                saved.getOrderId(), saved.getAmount(), saved.getStatus(), saved.getTransactionRef());
        return PaymentResponse.from(saved);
    }

    @Transactional
    public PaymentResponse refundByOrderId(Long orderId) {
        Payment payment = paymentRepository.findByOrderId(orderId)
                .orElseThrow(() -> new PaymentNotFoundException("Payment not found for order id: " + orderId));
        if (payment.getStatus() == PaymentStatus.SUCCEEDED) {
            payment.setStatus(PaymentStatus.REFUNDED);
            payment = paymentRepository.save(payment);
            log.info("Refunded payment orderId={} ref={}", orderId, payment.getTransactionRef());
        }
        return PaymentResponse.from(payment);
    }

    @Transactional(readOnly = true)
    public PaymentResponse getPaymentByOrderId(Long orderId, Long requesterId, boolean isAdmin) {
        Payment payment = paymentRepository.findByOrderId(orderId)
                .orElseThrow(() -> new PaymentNotFoundException("Payment not found for order id: " + orderId));
        if (!isAdmin && !payment.getUserId().equals(requesterId)) {
            throw new AccessDeniedException("You do not have access to this payment");
        }
        return PaymentResponse.from(payment);
    }
}
