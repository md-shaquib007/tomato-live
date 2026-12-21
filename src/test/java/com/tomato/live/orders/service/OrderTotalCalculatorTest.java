package com.tomato.live.orders.service;

import com.tomato.live.common.exception.BadRequestException;
import com.tomato.live.orders.service.OrderTotalCalculator.CalculatedTotals;
import com.tomato.live.orders.service.OrderTotalCalculator.LineItemInput;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrderTotalCalculatorTest {

    private final OrderTotalCalculator calculator = new OrderTotalCalculator();

    @Test
    void calculatesItemTotalsAndDeliveryFee() {
        CalculatedTotals totals = calculator.calculate(List.of(
                new LineItemInput("Tomato Burger", 2, new BigDecimal("8.50")),
                new LineItemInput("Fries", 1, new BigDecimal("3.00"))
        ));

        assertThat(totals.subtotal()).isEqualByComparingTo("20.00");
        assertThat(totals.deliveryFee()).isEqualByComparingTo("8.00");
        assertThat(totals.total()).isEqualByComparingTo("28.00");
        assertThat(totals.items()).hasSize(2);
        assertThat(totals.items().get(0).totalPrice()).isEqualByComparingTo("17.00");
    }

    @Test
    void rejectsNegativeQuantities() {
        assertThatThrownBy(() -> calculator.calculate(List.of(
                new LineItemInput("Tomato Burger", -1, new BigDecimal("8.50"))
        ))).isInstanceOf(BadRequestException.class);
    }

    @Test
    void rejectsZeroQuantities() {
        assertThatThrownBy(() -> calculator.calculate(List.of(
                new LineItemInput("Tomato Burger", 0, new BigDecimal("8.50"))
        ))).isInstanceOf(BadRequestException.class);
    }

    @Test
    void rejectsInvalidPrices() {
        assertThatThrownBy(() -> calculator.calculate(List.of(
                new LineItemInput("Tomato Burger", 1, new BigDecimal("-2.00"))
        ))).isInstanceOf(BadRequestException.class);
    }
}
