package com.tomato.live.simulator;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "tomato.simulator.enabled", havingValue = "true")
public class SimulatorCliRunner implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(SimulatorCliRunner.class);
    private final DispatchSimulator simulator;

    public SimulatorCliRunner(DispatchSimulator simulator) {
        this.simulator = simulator;
    }

    @Override
    public void run(String... args) throws Exception {
        DispatchSimulator.SimulationReport report = simulator.runSimulation(100, 200);
        log.info("SIMULATION REPORT: {}", report);
    }
}
