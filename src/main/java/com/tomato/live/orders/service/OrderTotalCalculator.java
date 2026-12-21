package com.tomato.live.orders.service;

import com.tomato.live.common.exception.BadRequestException;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

@Component
public class OrderTotalCalculator {

    public static final BigDecimal DEFAULT_DELIVERY_FEE = new BigDecimal("8.00");

    public record LineItemInput(String name, int quantity, BigDecimal unitPrice) {}

    public record CalculatedTotals(
            List<CalculatedLineItem> items,
            BigDecimal subtotal,
            BigDecimal deliveryFee,
            BigDecimal total
    ) {}

    public record CalculatedLineItem(
            String name,
            int quantity,
            BigDecimal unitPrice,
            BigDecimal totalPrice
    ) {}

    public CalculatedTotals calculate(List<LineItemInput> inputs) {
        if (inputs == null || inputs.isEmpty()) {
            throw new BadRequestException("EMPTY_ORDER_ITEMS", "Order must contain at least one item");
        }

        BigDecimal subtotal = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        List<CalculatedLineItem> calculated = new java.util.ArrayList<>(inputs.size());

        for (LineItemInput input : inputs) {
            if (input.name() == null || input.name().isBlank()) {
                throw new BadRequestException("INVALID_ITEM_NAME", "Item name is required");
            }
            if (input.quantity() <= 0) {
                throw new BadRequestException("INVALID_QUANTITY", "Item quantity must be positive");
            }
            if (input.unitPrice() == null || input.unitPrice().compareTo(BigDecimal.ZERO) < 0) {
                throw new BadRequestException("INVALID_UNIT_PRICE", "Item unit price must be non-negative");
            }

            BigDecimal unitPrice = input.unitPrice().setScale(2, RoundingMode.HALF_UP);
            BigDecimal lineTotal = unitPrice.multiply(BigDecimal.valueOf(input.quantity()))
                    .setScale(2, RoundingMode.HALF_UP);
            subtotal = subtotal.add(lineTotal);
            calculated.add(new CalculatedLineItem(input.name().trim(), input.quantity(), unitPrice, lineTotal));
        }

        BigDecimal deliveryFee = DEFAULT_DELIVERY_FEE.setScale(2, RoundingMode.HALF_UP);
        BigDecimal total = subtotal.add(deliveryFee).setScale(2, RoundingMode.HALF_UP);
        return new CalculatedTotals(calculated, subtotal, deliveryFee, total);
    }
}
