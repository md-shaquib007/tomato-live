package com.tomato.live.support.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class SupportDtos {

    private SupportDtos() {}

    public record SupportAskRequest(
            @NotNull UUID orderId,
            @NotBlank String question
    ) {}

    public record SupportAskResponse(
            UUID orderId,
            String answer,
            String orderStatus,
            String delayReason,
            Integer etaMinutes,
            boolean riderAssigned,
            boolean locationAvailable,
            Instant dataTimestamp,
            List<String> toolsUsed
    ) {}
}
