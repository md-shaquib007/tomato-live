package com.tomato.live.service.impl;


import com.tomato.live.service.PaymentSignatureVerifier;
import com.tomato.live.service.PaymentWebhookService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tomato.live.exception.BadRequestException;
import com.tomato.live.exception.ResourceNotFoundException;
import com.tomato.live.dao.OrderDao;
import com.tomato.live.entity.OrderEntity;
import com.tomato.live.entity.PaymentStatus;
import com.tomato.live.dao.PaymentEventDao;
import com.tomato.live.dto.PaymentDtos.PaymentWebhookRequest;
import com.tomato.live.dto.PaymentDtos.PaymentWebhookResponse;
import com.tomato.live.entity.PaymentEventEntity;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;
import java.util.Set;

@Service
public class PaymentWebhookServiceImpl implements PaymentWebhookService {

    private static final Logger log = LoggerFactory.getLogger(PaymentWebhookServiceImpl.class);

    private final PaymentSignatureVerifier signatureVerifier;
    private final PaymentEventDao paymentEventDao;
    private final OrderDao orderDao;
    private final ObjectMapper objectMapper;
    private final Validator validator;
    private final MeterRegistry meterRegistry;

    public PaymentWebhookServiceImpl(PaymentSignatureVerifier signatureVerifier,
                                 PaymentEventDao paymentEventDao,
                                 OrderDao orderDao,
                                 ObjectMapper objectMapper,
                                 Validator validator,
                                 MeterRegistry meterRegistry) {
        this.signatureVerifier = signatureVerifier;
        this.paymentEventDao = paymentEventDao;
        this.orderDao = orderDao;
        this.objectMapper = objectMapper;
        this.validator = validator;
        this.meterRegistry = meterRegistry;
    }

    @Transactional
    public PaymentWebhookResponse processWebhook(String signatureHeader, String rawBody) {
        long sigTimestamp;
        try {
            sigTimestamp = signatureVerifier.verifyAndExtractTimestamp(signatureHeader, rawBody);
        } catch (RuntimeException ex) {
            meterRegistry.counter("tomato.payments.webhook", "outcome", "rejected").increment();
            log.warn("Payment webhook rejected: {}", ex.getMessage());
            throw ex;
        }

        PaymentWebhookRequest request;
        try {
            request = objectMapper.readValue(rawBody, PaymentWebhookRequest.class);
        } catch (Exception ex) {
            meterRegistry.counter("tomato.payments.webhook", "outcome", "rejected").increment();
            throw new BadRequestException("INVALID_WEBHOOK_BODY", "Malformed payment webhook JSON");
        }

        Set<ConstraintViolation<PaymentWebhookRequest>> violations = validator.validate(request);
        if (!violations.isEmpty()) {
            meterRegistry.counter("tomato.payments.webhook", "outcome", "rejected").increment();
            throw new BadRequestException("INVALID_WEBHOOK_BODY", "Missing required payment webhook fields");
        }

        Optional<PaymentEventEntity> existing = paymentEventDao.findByExternalEventId(request.id());
        if (existing.isPresent()) {
            OrderEntity existingOrder = orderDao.findById(existing.get().getOrderId()).orElse(null);
            String currentStatus = existingOrder != null ? existingOrder.getPaymentStatus().name() : "UNKNOWN";
            meterRegistry.counter("tomato.payments.webhook", "outcome", "duplicate").increment();
            return new PaymentWebhookResponse(true, true, request.id(), existing.get().getOrderId(), currentStatus);
        }

        OrderEntity order = orderDao.findByIdForUpdate(request.data().orderId())
                .orElseThrow(() -> new ResourceNotFoundException("ORDER_NOT_FOUND", "Order not found"));

        if (request.data().amount().compareTo(order.getTotal()) != 0) {
            meterRegistry.counter("tomato.payments.webhook", "outcome", "rejected").increment();
            throw new BadRequestException("AMOUNT_MISMATCH",
                    "Payment amount does not match order total");
        }

        switch (request.type()) {
            case "payment.succeeded" -> order.setPaymentStatus(PaymentStatus.SUCCEEDED);
            case "payment.failed" -> {
                if (order.getPaymentStatus() != PaymentStatus.SUCCEEDED) {
                    order.setPaymentStatus(PaymentStatus.FAILED);
                }
            }
            default -> throw new BadRequestException("UNSUPPORTED_EVENT_TYPE",
                    "Unsupported payment event type: " + request.type());
        }

        orderDao.save(order);

        PaymentEventEntity event = new PaymentEventEntity();
        event.setExternalEventId(request.id());
        event.setEventType(request.type());
        event.setOrderId(order.getId());
        event.setAmount(request.data().amount());
        event.setSignatureTimestamp(sigTimestamp);
        event.setProcessedAt(Instant.now());
        event.setPayloadHash(sha256Hex(rawBody));
        paymentEventDao.save(event);

        meterRegistry.counter("tomato.payments.webhook", "outcome", "success").increment();
        log.info("Payment processed: eventId={}, orderId={}, type={}, paymentStatus={}",
                request.id(), order.getId(), request.type(), order.getPaymentStatus());

        return new PaymentWebhookResponse(true, false, request.id(), order.getId(), order.getPaymentStatus().name());
    }

    private String sha256Hex(String input) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
