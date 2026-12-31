package com.shopmesh.payment.service;

import com.shopmesh.payment.dto.PaymentRequest;
import com.shopmesh.payment.dto.PaymentResponse;
import com.shopmesh.payment.dto.UpiIntentRequest;
import com.shopmesh.payment.dto.UpiIntentResponse;
import com.shopmesh.payment.entity.Payment;
import com.shopmesh.payment.entity.PaymentMethod;
import com.shopmesh.payment.entity.PaymentStatus;
import com.shopmesh.payment.repository.PaymentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock
    private PaymentRepository paymentRepository;

    private PaymentService paymentService;

    @BeforeEach
    void setUp() {
        UpiQrService upiQrService = new UpiQrService("shopmesh.store@okaxis", "ShopMesh Store");
        paymentService = new PaymentService(paymentRepository, upiQrService);
    }

    @Test
    void processPaymentSucceeds() {
        when(paymentRepository.findByOrderId(10L)).thenReturn(Optional.empty());
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            p.setId(1L);
            return p;
        });

        PaymentResponse res = paymentService.processPayment(
                new PaymentRequest(10L, 4L, new BigDecimal("1799.00"), false));

        assertThat(res.status()).isEqualTo(PaymentStatus.SUCCEEDED);
        assertThat(res.paymentMethod()).isEqualTo(PaymentMethod.CARD_DEMO);
        assertThat(res.transactionRef()).startsWith("TXN-");
    }

    @Test
    void createUpiIntentGeneratesValidUriAndSvgQr() {
        UpiIntentResponse intent = paymentService.createUpiIntent(
                new UpiIntentRequest(new BigDecimal("2499.00"), PaymentMethod.UPI_COLLECT, "Disha@OkIcici", "Order Test"));

        assertThat(intent.merchantVpa()).isEqualTo("shopmesh.store@okaxis");
        assertThat(intent.customerUpiId()).isEqualTo("disha@okicici");
        assertThat(intent.transactionRef()).startsWith("UPI-");
        assertThat(intent.upiUri()).contains("upi://pay?pa=shopmesh.store%40okaxis", "am=2499.00", "cu=INR");
        assertThat(intent.gpayUri()).startsWith("tez://upi/pay?");
        assertThat(intent.phonepeUri()).startsWith("phonepe://pay?");
        assertThat(intent.qrSvg()).contains("<svg", "</svg>");
    }

    @Test
    void createUpiIntentRejectsInvalidUpiId() {
        assertThatThrownBy(() -> paymentService.createUpiIntent(
                new UpiIntentRequest(new BigDecimal("500.00"), PaymentMethod.UPI_COLLECT, "invalid-upi", null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid UPI ID");
    }

    @Test
    void codPaymentStaysPendingForDeliveryCollection() {
        when(paymentRepository.findByOrderId(15L)).thenReturn(Optional.empty());
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            p.setId(5L);
            return p;
        });

        PaymentResponse res = paymentService.processPayment(new PaymentRequest(
                15L, 4L, new BigDecimal("999.00"), false, PaymentMethod.COD, null, null, null));

        assertThat(res.status()).isEqualTo(PaymentStatus.PENDING);
        assertThat(res.paymentMethod()).isEqualTo(PaymentMethod.COD);
        assertThat(res.transactionRef()).startsWith("COD-");
    }

    @Test
    void upiPaymentPreservesGeneratedIntentTransactionRef() {
        UpiIntentResponse intent = paymentService.createUpiIntent(
                new UpiIntentRequest(new BigDecimal("1799.00"), PaymentMethod.UPI_QR, null, "Order"));
        when(paymentRepository.findByOrderId(16L)).thenReturn(Optional.empty());
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            p.setId(6L);
            return p;
        });

        PaymentResponse res = paymentService.processPayment(new PaymentRequest(
                16L, 4L, new BigDecimal("1799.00"), false,
                PaymentMethod.UPI_QR, null, "436512345678", intent.transactionRef()));

        assertThat(res.status()).isEqualTo(PaymentStatus.SUCCEEDED);
        assertThat(res.transactionRef()).isEqualTo(intent.transactionRef());
        assertThat(res.utrReference()).isEqualTo("436512345678");
    }

    @Test
    void processPaymentSimulatedFailureRecordsFailed() {
        when(paymentRepository.findByOrderId(11L)).thenReturn(Optional.empty());
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            p.setId(2L);
            return p;
        });

        PaymentResponse res = paymentService.processPayment(
                new PaymentRequest(11L, 4L, new BigDecimal("1799.00"), true));

        assertThat(res.status()).isEqualTo(PaymentStatus.FAILED);
        assertThat(res.failureReason()).isNotBlank();
    }

    @Test
    void nonOwnerCannotViewPayment() {
        Payment payment = new Payment(10L, 4L, new BigDecimal("1799.00"), PaymentStatus.SUCCEEDED, "TXN-1", null);
        when(paymentRepository.findByOrderId(10L)).thenReturn(Optional.of(payment));

        assertThatThrownBy(() -> paymentService.getPaymentByOrderId(10L, 99L, false))
                .isInstanceOf(AccessDeniedException.class);
    }
}
