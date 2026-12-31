package com.shopmesh.payment.service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.Map;
import java.util.regex.Pattern;

@Service
public class UpiQrService {

    private static final Pattern UPI_VPA_PATTERN = Pattern.compile("^[A-Za-z0-9._-]{2,64}@[A-Za-z0-9]{2,32}$");

    private final String merchantVpa;
    private final String merchantName;

    public UpiQrService(
            @Value("${app.upi.merchant-vpa:shopmesh.store@okaxis}") String merchantVpa,
            @Value("${app.upi.merchant-name:ShopMesh Store}") String merchantName) {
        this.merchantVpa = (merchantVpa == null || merchantVpa.isBlank()) ? "shopmesh.store@okaxis" : merchantVpa.trim();
        this.merchantName = (merchantName == null || merchantName.isBlank()) ? "ShopMesh Store" : merchantName.trim();
    }

    public String getMerchantVpa() {
        return merchantVpa;
    }

    public String getMerchantName() {
        return merchantName;
    }

    public String normalizeAndValidateUpiId(String upiId, boolean required) {
        if (upiId == null || upiId.isBlank()) {
            if (required) {
                throw new IllegalArgumentException("Please enter your UPI ID (e.g. yourname@okicici or mobile@ybl)");
            }
            return null;
        }
        String trimmed = upiId.trim().toLowerCase();
        if (!UPI_VPA_PATTERN.matcher(trimmed).matches()) {
            throw new IllegalArgumentException("Invalid UPI ID format. Example: name@okicici, name@ybl, or mobile@paytm");
        }
        return trimmed;
    }

    public String buildQueryString(BigDecimal amount, String transactionRef, String note) {
        String cleanAmount = amount.setScale(2, RoundingMode.HALF_UP).toPlainString();
        String cleanNote = (note == null || note.isBlank()) ? "ShopMesh Order Payment" : note.trim();
        return "pa=" + encode(merchantVpa)
                + "&pn=" + encode(merchantName)
                + "&tr=" + encode(transactionRef)
                + "&tn=" + encode(cleanNote)
                + "&am=" + encode(cleanAmount)
                + "&cu=INR";
    }

    public String buildUpiUri(BigDecimal amount, String transactionRef, String note) {
        return "upi://pay?" + buildQueryString(amount, transactionRef, note);
    }

    public String generateQrSvg(String payload) {
        try {
            Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
            hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
            hints.put(EncodeHintType.MARGIN, 2);
            hints.put(EncodeHintType.CHARACTER_SET, StandardCharsets.UTF_8.name());

            BitMatrix matrix = new QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, 0, 0, hints);
            int width = matrix.getWidth();
            int height = matrix.getHeight();

            StringBuilder path = new StringBuilder();
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    if (matrix.get(x, y)) {
                        path.append('M').append(x).append(',').append(y).append("h1v1h-1z");
                    }
                }
            }

            return "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 "
                    + width + " " + height
                    + "\" shape-rendering=\"crispEdges\" role=\"img\" aria-label=\"UPI Payment QR Code\">"
                    + "<rect width=\"" + width + "\" height=\"" + height + "\" fill=\"#ffffff\"/>"
                    + "<path fill=\"#000000\" d=\"" + path + "\"/>"
                    + "</svg>";
        } catch (WriterException ex) {
            throw new IllegalStateException("Failed to generate UPI QR code", ex);
        }
    }

    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
