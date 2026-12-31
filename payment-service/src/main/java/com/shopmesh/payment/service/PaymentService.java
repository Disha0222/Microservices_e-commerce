package com.shopmesh.payment.service;

import com.shopmesh.payment.dto.PaymentRequest;
import com.shopmesh.payment.dto.PaymentResponse;
import com.shopmesh.payment.dto.UpiIntentRequest;
import com.shopmesh.payment.dto.UpiIntentResponse;
import com.shopmesh.payment.entity.Payment;
import com.shopmesh.payment.entity.PaymentMethod;
import com.shopmesh.payment.entity.PaymentStatus;
import com.shopmesh.payment.exception.PaymentNotFoundException;
import com.shopmesh.payment.repository.PaymentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);
    private static final Pattern SAFE_TXN_REF_PATTERN = Pattern.compile("^(UPI|TXN|COD)-[A-Z0-9-]{6,24}$");

    private final PaymentRepository paymentRepository;
    private final UpiQrService upiQrService;

    public PaymentService(PaymentRepository paymentRepository, UpiQrService upiQrService) {
        this.paymentRepository = paymentRepository;
        this.upiQrService = upiQrService;
    }

    public UpiIntentResponse createUpiIntent(UpiIntentRequest request) {
        PaymentMethod method = request.method() == PaymentMethod.UPI_COLLECT
                ? PaymentMethod.UPI_COLLECT
                : PaymentMethod.UPI_QR;
        String customerUpiId = upiQrService.normalizeAndValidateUpiId(
                request.customerUpiId(),
                method == PaymentMethod.UPI_COLLECT
        );
        String txnRef = "UPI-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase();
        String query = upiQrService.buildQueryString(request.amount(), txnRef, request.orderNote());
        String upiUri = "upi://pay?" + query;
        String gpayUri = "tez://upi/pay?" + query;
        String phonepeUri = "phonepe://pay?" + query;
        String paytmUri = "paytmmp://pay?" + query;
        String qrSvg = upiQrService.generateQrSvg(upiUri);

        return new UpiIntentResponse(
                upiQrService.getMerchantVpa(),
                upiQrService.getMerchantName(),
                customerUpiId,
                request.amount(),
                method,
                txnRef,
                upiUri,
                gpayUri,
                phonepeUri,
                paytmUri,
                qrSvg,
                request.orderNote()
        );
    }

    @Transactional
    public PaymentResponse processPayment(PaymentRequest request) {
        var existing = paymentRepository.findByOrderId(request.orderId());
        if (existing.isPresent()) {
            return PaymentResponse.from(existing.get());
        }

        PaymentMethod method = request.paymentMethod() != null ? request.paymentMethod() : PaymentMethod.CARD_DEMO;
        String customerUpiId = upiQrService.normalizeAndValidateUpiId(
                request.upiId(),
                method == PaymentMethod.UPI_COLLECT
        );

        String prefix = switch (method) {
            case UPI_QR, UPI_COLLECT -> "UPI-";
            case COD -> "COD-";
            case CARD_DEMO -> "TXN-";
        };
        String txnRef = (request.transactionRef() != null && SAFE_TXN_REF_PATTERN.matcher(request.transactionRef().trim()).matches())
                ? request.transactionRef().trim()
                : prefix + UUID.randomUUID().toString().substring(0, 12).toUpperCase();

        String upiUri = (method == PaymentMethod.UPI_QR || method == PaymentMethod.UPI_COLLECT)
                ? upiQrService.buildUpiUri(request.amount(), txnRef, "ShopMesh Order #" + request.orderId())
                : null;
        String utrRef = (request.utrReference() == null || request.utrReference().isBlank())
                ? null
                : request.utrReference().trim();

        boolean failed = request.shouldSimulateFailure();
        PaymentStatus status;
        String failureReason;
        if (failed) {
            status = PaymentStatus.FAILED;
            failureReason = method == PaymentMethod.UPI_QR || method == PaymentMethod.UPI_COLLECT
                    ? "UPI payment cancelled or timed out"
                    : "Payment declined by mock processor";
        } else if (method == PaymentMethod.COD) {
            status = PaymentStatus.PENDING;
            failureReason = null;
        } else {
            status = PaymentStatus.SUCCEEDED;
            failureReason = null;
        }

        Payment payment = new Payment(
                request.orderId(),
                request.userId(),
                request.amount(),
                method,
                status,
                txnRef,
                customerUpiId,
                upiUri,
                utrRef,
                failureReason
        );
        Payment saved = paymentRepository.save(payment);
        log.info("Processed payment orderId={} method={} amount={} status={} ref={}",
                saved.getOrderId(), saved.getPaymentMethod(), saved.getAmount(), saved.getStatus(), saved.getTransactionRef());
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
