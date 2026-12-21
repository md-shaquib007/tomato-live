package com.tomato.live.simulator;



import lombok.RequiredArgsConstructor;import lombok.extern.slf4j.Slf4j;import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "tomato.simulator.enabled", havingValue = "true")
@Slf4j
@RequiredArgsConstructor
public class SimulatorCliRunner implements CommandLineRunner {
    private final DispatchSimulator simulator;
    @Override
    public void run(String... args) throws Exception {
        DispatchSimulator.SimulationReport report = simulator.runSimulation(100, 200);
        log.info("SIMULATION REPORT: {}", report);
    }
}
