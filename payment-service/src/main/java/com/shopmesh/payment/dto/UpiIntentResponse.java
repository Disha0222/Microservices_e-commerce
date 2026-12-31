package com.shopmesh.payment.dto;

import com.shopmesh.payment.entity.PaymentMethod;

import java.math.BigDecimal;

public record UpiIntentResponse(
        String merchantVpa,
        String merchantName,
        String customerUpiId,
        BigDecimal amount,
        PaymentMethod method,
        String transactionRef,
        String upiUri,
        String gpayUri,
        String phonepeUri,
        String paytmUri,
        String qrSvg,
        String note
) {
}
