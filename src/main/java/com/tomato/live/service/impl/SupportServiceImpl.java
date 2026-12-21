package com.tomato.live.service.impl;


import com.tomato.live.service.SupportService;
import com.tomato.live.service.SupportTools;
import com.tomato.live.security.AuthenticatedUser;
import com.tomato.live.entity.OrderEntity;
import com.tomato.live.entity.OrderStatus;
import com.tomato.live.dao.RiderLocationDao.LocationSnapshot;
import com.tomato.live.dto.SupportDtos.SupportAskRequest;
import com.tomato.live.dto.SupportDtos.SupportAskResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Service
public class SupportServiceImpl implements SupportService {

    private final SupportTools tools;

    public SupportServiceImpl(SupportTools tools) {
        this.tools = tools;
    }

    @Transactional(readOnly = true)
    public SupportAskResponse ask(SupportAskRequest request, AuthenticatedUser caller) {
        Instant now = Instant.now();
        Optional<OrderEntity> orderOpt = tools.get_order_status(request.orderId());

        if (orderOpt.isEmpty() || !hasAccess(orderOpt.get(), caller)) {
            return new SupportAskResponse(
                    request.orderId(),
                    "I cannot access details for that order. Please verify the order ID and your account.",
                    null,
                    "unknown",
                    null,
                    false,
                    false,
                    now,
                    List.of("get_order_status")
            );
        }

        OrderEntity order = orderOpt.get();
        boolean riderAssigned = order.getAssignedRiderId() != null;
        Optional<LocationSnapshot> locationOpt = tools.get_latest_rider_location(order.getId());
        boolean locationAvailable = locationOpt.isPresent();
        Integer etaMinutes = tools.calculate_order_eta(order.getId());
        String delayReason = tools.classify_delay_reason(order.getId());

        String answer = buildGroundedAnswer(request.question(), order, riderAssigned, locationOpt.orElse(null), etaMinutes, delayReason, now);

        return new SupportAskResponse(
                order.getId(),
                answer,
                order.getStatus().name(),
                delayReason,
                etaMinutes,
                riderAssigned,
                locationAvailable,
                now,
                List.of("get_order_status", "get_latest_rider_location", "calculate_order_eta", "classify_delay_reason")
        );
    }

    private String buildGroundedAnswer(String question,
                                       OrderEntity order,
                                       boolean riderAssigned,
                                       LocationSnapshot location,
                                       Integer etaMinutes,
                                       String delayReason,
                                       Instant dataTimestamp) {
        String q = question.toLowerCase(Locale.ROOT);
        String riderPart = riderAssigned
                ? "A rider is assigned (" + order.getAssignedRiderId() + ")."
                : "No rider is assigned yet.";
        String locationPart = location != null
                ? String.format("Latest rider location is (%.5f, %.5f) recorded at %s.",
                location.latitude(), location.longitude(), location.recordedAt())
                : "Rider location is currently unavailable.";
        String etaPart = etaMinutes != null
                ? "Estimated arrival is " + etaMinutes + " minute(s)."
                : "ETA is currently unavailable.";

        if (q.contains("late") || q.contains("delay") || q.contains("why")) {
            return String.format("Order %s is currently %s (payment: %s). %s Primary operational reason: %s. %s (Data as of %s)",
                    order.getId(), order.getStatus(), order.getPaymentStatus(), riderPart, delayReason, etaPart, dataTimestamp);
        }
        if (q.contains("eta") || q.contains("when") || q.contains("long")) {
            return String.format("Order %s is currently %s. %s %s %s (Data as of %s)",
                    order.getId(), order.getStatus(), riderPart, etaPart, locationPart, dataTimestamp);
        }
        if (q.contains("picked up") || q.contains("pickup")) {
            boolean pickedUp = order.getStatus() == OrderStatus.PICKED_UP || order.getStatus() == OrderStatus.DELIVERED;
            String pickedMsg = pickedUp
                    ? "Yes, your order has been picked up (status: " + order.getStatus() + ")."
                    : "No, your order has not been picked up yet (status: " + order.getStatus() + ").";
            return String.format("%s %s %s (Data as of %s)", pickedMsg, riderPart, etaPart, dataTimestamp);
        }

        return String.format("Order %s is currently %s (payment: %s). %s %s %s (Data as of %s)",
                order.getId(), order.getStatus(), order.getPaymentStatus(), riderPart, locationPart, etaPart, dataTimestamp);
    }

    private boolean hasAccess(OrderEntity order, AuthenticatedUser caller) {
        if (caller.isAdmin()) {
            return true;
        }
        return switch (caller.role()) {
            case CUSTOMER -> order.getCustomerId().equals(caller.actorId());
            case RESTAURANT -> order.getRestaurantId().equals(caller.actorId());
            case RIDER -> order.getAssignedRiderId() != null && order.getAssignedRiderId().equals(caller.actorId());
            case ADMIN -> true;
        };
    }
}
