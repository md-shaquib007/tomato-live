package com.tomato.live.integration;

import com.tomato.live.simulator.DispatchSimulator;
import com.tomato.live.simulator.DispatchSimulator.SimulationReport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

class SimulatorIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private DispatchSimulator simulator;

    @Test
    void runs100Riders200OrdersSimulationWithoutViolations() throws Exception {
        SimulationReport report = simulator.runSimulation(100, 200);
        assertThat(report.totalRiders()).isEqualTo(100);
        assertThat(report.totalOrders()).isEqualTo(200);
        assertThat(report.duplicateAssignments()).isZero();
        assertThat(report.capacityViolations()).isZero();
        assertThat(report.assignedOrders()).isEqualTo(200);
        assertThat(report.unassignedOrders()).isZero();
    }
}
