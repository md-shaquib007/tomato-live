package com.tomato.live.payments.service;

import com.tomato.live.common.exception.UnauthorizedException;
import com.tomato.live.config.TomatoProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PaymentSignatureVerifierTest {

    private static final String SECRET = "whsec_aiopen_r2_test";
    private static final Instant FIXED_NOW = Instant.parse("2025-01-01T10:00:00Z");

    private PaymentSignatureVerifier verifier;

    @BeforeEach
    void setUp() {
        TomatoProperties props = new TomatoProperties();
        props.getPayment().setWebhookSecret(SECRET);
        props.getPayment().setToleranceSeconds(300);
        verifier = new PaymentSignatureVerifier(props, Clock.fixed(FIXED_NOW, ZoneOffset.UTC));
    }

    @Test
    void validSignatureSucceeds() {
        long ts = FIXED_NOW.getEpochSecond();
        String body = "{\"id\":\"evt_1\",\"type\":\"payment.succeeded\"}";
        String sig = "t=" + ts + ",v1=" + PaymentSignatureVerifier.computeHmacSha256Hex(SECRET, ts + "." + body);

        long extracted = verifier.verifyAndExtractTimestamp(sig, body);
        assertThat(extracted).isEqualTo(ts);
    }

    @Test
    void forgedSignatureFails() {
        long ts = FIXED_NOW.getEpochSecond();
        String body = "{\"id\":\"evt_1\",\"type\":\"payment.succeeded\"}";
        String sig = "t=" + ts + ",v1=0000000000000000000000000000000000000000000000000000000000000000";

        assertThatThrownBy(() -> verifier.verifyAndExtractTimestamp(sig, body))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessageContaining("verification failed");
    }

    @Test
    void malformedSignatureFails() {
        assertThatThrownBy(() -> verifier.verifyAndExtractTimestamp("invalid-header", "{}"))
                .isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(() -> verifier.verifyAndExtractTimestamp(null, "{}"))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void expiredTimestampFails() {
        long expiredTs = FIXED_NOW.minusSeconds(600).getEpochSecond();
        String body = "{\"id\":\"evt_1\"}";
        String sig = "t=" + expiredTs + ",v1=" + PaymentSignatureVerifier.computeHmacSha256Hex(SECRET, expiredTs + "." + body);

        assertThatThrownBy(() -> verifier.verifyAndExtractTimestamp(sig, body))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessageContaining("tolerance");
    }

    @Test
    void rawBodyChangesInvalidateSignature() {
        long ts = FIXED_NOW.getEpochSecond();
        String originalBody = "{\"id\":\"evt_1\",\"amount\":25.00}";
        String tamperedBody = "{\"id\":\"evt_1\", \"amount\": 25.00}";
        String sig = "t=" + ts + ",v1=" + PaymentSignatureVerifier.computeHmacSha256Hex(SECRET, ts + "." + originalBody);

        assertThatThrownBy(() -> verifier.verifyAndExtractTimestamp(sig, tamperedBody))
                .isInstanceOf(UnauthorizedException.class);
    }
}
