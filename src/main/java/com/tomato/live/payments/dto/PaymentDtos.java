package com.tomato.live.payments.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.UUID;

public final class PaymentDtos {

    private PaymentDtos() {}

    public record PaymentWebhookRequest(
            @NotBlank String id,
            @NotBlank String type,
            @NotNull @Valid PaymentData data
    ) {}

    public record PaymentData(
            @NotNull UUID orderId,
            @NotNull BigDecimal amount
    ) {}

    public record PaymentWebhookResponse(
            boolean received,
            boolean duplicate,
            String eventId,
            UUID orderId,
            String paymentStatus
    ) {}
}
