package com.tomato.live.service;

import com.tomato.live.dto.PaymentDtos.PaymentWebhookResponse;

public interface PaymentWebhookService {
    PaymentWebhookResponse processWebhook(String signatureHeader, String rawBody);
}
