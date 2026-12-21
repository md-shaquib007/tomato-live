package com.tomato.live.tracking.service;

import com.tomato.live.config.TomatoProperties;
import com.tomato.live.orders.entity.OrderStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class EtaCalculatorTest {

    private static final Instant FIXED_NOW = Instant.parse("2025-01-01T10:00:00Z");
    private EtaCalculator calculator;

    @BeforeEach
    void setUp() {
        TomatoProperties props = new TomatoProperties();
        props.getDispatch().setAverageRiderSpeedKmh(25);
        props.getDispatch().setPrepBufferMinutes(5);
        props.getDispatch().setStaleLocationSeconds(45);
        props.getDispatch().setStaleLocationBufferMinutes(3);
        calculator = new EtaCalculator(props, Clock.fixed(FIXED_NOW, ZoneOffset.UTC));
    }

    @Test
    void calculatesDistance() {
        double dist = EtaCalculator.haversineMeters(12.9716, 77.5946, 12.9816, 77.5946);
        assertThat(dist).isBetween(1000.0, 1200.0);
    }

    @Test
    void calculatesSensibleEta() {
        Integer etaReady = calculator.calculateEtaMinutes(
                12.9716, 77.5946, FIXED_NOW.minusSeconds(5),
                12.9816, 77.5946, OrderStatus.READY
        );
        Integer etaPickedUp = calculator.calculateEtaMinutes(
                12.9716, 77.5946, FIXED_NOW.minusSeconds(5),
                12.9816, 77.5946, OrderStatus.PICKED_UP
        );

        assertThat(etaReady).isNotNull().isGreaterThan(etaPickedUp);
        assertThat(etaPickedUp).isBetween(2, 5);
    }

    @Test
    void handlesMissingLocation() {
        Integer eta = calculator.calculateEtaMinutes(null, 77.5946, FIXED_NOW, 12.98, 77.59, OrderStatus.READY);
        assertThat(eta).isNull();
    }

    @Test
    void handlesStaleLocation() {
        Integer freshEta = calculator.calculateEtaMinutes(
                12.9716, 77.5946, FIXED_NOW.minusSeconds(10),
                12.9816, 77.5946, OrderStatus.PICKED_UP
        );
        Integer staleEta = calculator.calculateEtaMinutes(
                12.9716, 77.5946, FIXED_NOW.minusSeconds(120),
                12.9816, 77.5946, OrderStatus.PICKED_UP
        );
        assertThat(staleEta).isEqualTo(freshEta + 3);
    }
}
