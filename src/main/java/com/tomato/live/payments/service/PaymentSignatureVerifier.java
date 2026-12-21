package com.tomato.live.payments.service;

import com.tomato.live.common.exception.UnauthorizedException;
import com.tomato.live.config.TomatoProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;

@Component
public class PaymentSignatureVerifier {

    private static final String HMAC_ALGORITHM = "HmacSHA256";

    private final TomatoProperties properties;
    private final Clock clock;

    @Autowired
    public PaymentSignatureVerifier(TomatoProperties properties) {
        this(properties, Clock.systemUTC());
    }

    public PaymentSignatureVerifier(TomatoProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    public long verifyAndExtractTimestamp(String signatureHeader, String rawBody) {
        if (signatureHeader == null || signatureHeader.isBlank()) {
            throw new UnauthorizedException("MISSING_WEBHOOK_SIGNATURE", "Missing X-Signature header");
        }
        if (rawBody == null) {
            throw new UnauthorizedException("INVALID_WEBHOOK_PAYLOAD", "Missing request body");
        }

        Long timestamp = null;
        String providedSig = null;
        String[] parts = signatureHeader.split(",");
        for (String part : parts) {
            String trimmed = part.trim();
            if (trimmed.startsWith("t=")) {
                try {
                    timestamp = Long.parseLong(trimmed.substring(2));
                } catch (NumberFormatException ex) {
                    throw new UnauthorizedException("MALFORMED_WEBHOOK_SIGNATURE", "Invalid signature timestamp");
                }
            } else if (trimmed.startsWith("v1=")) {
                providedSig = trimmed.substring(3).trim();
            }
        }

        if (timestamp == null || providedSig == null || providedSig.isBlank()) {
            throw new UnauthorizedException("MALFORMED_WEBHOOK_SIGNATURE", "Malformed X-Signature header");
        }

        long nowSeconds = Instant.now(clock).getEpochSecond();
        long tolerance = properties.getPayment().getToleranceSeconds();
        if (Math.abs(nowSeconds - timestamp) > tolerance) {
            throw new UnauthorizedException("EXPIRED_WEBHOOK_SIGNATURE", "Webhook signature timestamp is outside tolerance");
        }

        String signedPayload = timestamp + "." + rawBody;
        String expectedSig = computeHmacSha256Hex(properties.getPayment().getWebhookSecret(), signedPayload);

        byte[] expectedBytes = expectedSig.getBytes(StandardCharsets.UTF_8);
        byte[] providedBytes = providedSig.toLowerCase().getBytes(StandardCharsets.UTF_8);

        if (!MessageDigest.isEqual(expectedBytes, providedBytes)) {
            throw new UnauthorizedException("INVALID_WEBHOOK_SIGNATURE", "Webhook signature verification failed");
        }

        return timestamp;
    }

    public static String computeHmacSha256Hex(String secret, String payload) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM));
            byte[] rawHmac = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(rawHmac);
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("Failed to compute HMAC-SHA256", e);
        }
    }
}
