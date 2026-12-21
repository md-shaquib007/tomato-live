package com.tomato.live.payments.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.tomato.live.common.exception.BadRequestException;
import com.tomato.live.common.exception.ResourceNotFoundException;
import com.tomato.live.config.TomatoProperties;
import com.tomato.live.orders.dao.OrderDao;
import com.tomato.live.orders.entity.OrderEntity;
import com.tomato.live.orders.entity.OrderStatus;
import com.tomato.live.orders.entity.PaymentStatus;
import com.tomato.live.payments.dao.PaymentEventDao;
import com.tomato.live.payments.dto.PaymentDtos.PaymentWebhookResponse;
import com.tomato.live.payments.entity.PaymentEventEntity;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentWebhookServiceTest {

    private static final String SECRET = "whsec_aiopen_r2_test";

    @Mock
    private PaymentEventDao paymentEventDao;

    @Mock
    private OrderDao orderDao;

    private PaymentWebhookService service;

    @BeforeEach
    void setUp() {
        TomatoProperties props = new TomatoProperties();
        props.getPayment().setWebhookSecret(SECRET);
        props.getPayment().setToleranceSeconds(300);

        PaymentSignatureVerifier verifier = new PaymentSignatureVerifier(props);
        ObjectMapper mapper = new ObjectMapper().setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        service = new PaymentWebhookService(verifier, paymentEventDao, orderDao, mapper, validator, new SimpleMeterRegistry());
    }

    @Test
    void processesPaymentOnce() {
        UUID orderId = UUID.randomUUID();
        OrderEntity order = new OrderEntity();
        order.setId(orderId);
        order.setStatus(OrderStatus.PLACED);
        order.setPaymentStatus(PaymentStatus.PENDING);
        order.setTotal(new BigDecimal("25.00"));

        when(paymentEventDao.findByExternalEventId("evt_1")).thenReturn(Optional.empty());
        when(orderDao.findByIdForUpdate(orderId)).thenReturn(Optional.of(order));
        when(orderDao.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(paymentEventDao.save(any())).thenAnswer(inv -> inv.getArgument(0));

        String body = "{\"id\":\"evt_1\",\"type\":\"payment.succeeded\",\"data\":{\"order_id\":\"" + orderId + "\",\"amount\":25.00}}";
        PaymentWebhookResponse resp = service.processWebhook(sign(body), body);

        assertThat(resp.received()).isTrue();
        assertThat(resp.duplicate()).isFalse();
        assertThat(resp.paymentStatus()).isEqualTo("SUCCEEDED");
        assertThat(order.getPaymentStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
        verify(paymentEventDao).save(any());
    }

    @Test
    void replayIsIdempotent() {
        UUID orderId = UUID.randomUUID();
        PaymentEventEntity existing = new PaymentEventEntity();
        existing.setExternalEventId("evt_1");
        existing.setOrderId(orderId);

        OrderEntity order = new OrderEntity();
        order.setId(orderId);
        order.setPaymentStatus(PaymentStatus.SUCCEEDED);

        when(paymentEventDao.findByExternalEventId("evt_1")).thenReturn(Optional.of(existing));
        when(orderDao.findById(orderId)).thenReturn(Optional.of(order));

        String body = "{\"id\":\"evt_1\",\"type\":\"payment.succeeded\",\"data\":{\"order_id\":\"" + orderId + "\",\"amount\":25.00}}";
        PaymentWebhookResponse resp = service.processWebhook(sign(body), body);

        assertThat(resp.duplicate()).isTrue();
        assertThat(resp.paymentStatus()).isEqualTo("SUCCEEDED");
        verify(orderDao, never()).save(any());
        verify(paymentEventDao, never()).save(any());
    }

    @Test
    void amountMismatchFails() {
        UUID orderId = UUID.randomUUID();
        OrderEntity order = new OrderEntity();
        order.setId(orderId);
        order.setTotal(new BigDecimal("25.00"));
        order.setPaymentStatus(PaymentStatus.PENDING);

        when(paymentEventDao.findByExternalEventId("evt_2")).thenReturn(Optional.empty());
        when(orderDao.findByIdForUpdate(orderId)).thenReturn(Optional.of(order));

        String body = "{\"id\":\"evt_2\",\"type\":\"payment.succeeded\",\"data\":{\"order_id\":\"" + orderId + "\",\"amount\":10.00}}";
        assertThatThrownBy(() -> service.processWebhook(sign(body), body))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("match");
    }

    @Test
    void unknownOrderFailsSafely() {
        UUID orderId = UUID.randomUUID();
        when(paymentEventDao.findByExternalEventId("evt_3")).thenReturn(Optional.empty());
        when(orderDao.findByIdForUpdate(orderId)).thenReturn(Optional.empty());

        String body = "{\"id\":\"evt_3\",\"type\":\"payment.succeeded\",\"data\":{\"order_id\":\"" + orderId + "\",\"amount\":25.00}}";
        assertThatThrownBy(() -> service.processWebhook(sign(body), body))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    private String sign(String body) {
        long ts = Instant.now().getEpochSecond();
        return "t=" + ts + ",v1=" + PaymentSignatureVerifier.computeHmacSha256Hex(SECRET, ts + "." + body);
    }
}
