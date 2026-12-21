package com.tomato.live.eval.controller;

import com.tomato.live.eval.dto.EvalDtos.CreateEvalActorsRequest;
import com.tomato.live.eval.dto.EvalDtos.CreateEvalActorsResponse;
import com.tomato.live.eval.service.EvalActorService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/eval")
@Tag(name = "Evaluation", description = "Test actor provisioning when EVAL_MODE=true")
public class EvalController {

    private final EvalActorService evalActorService;

    public EvalController(EvalActorService evalActorService) {
        this.evalActorService = evalActorService;
    }

    @PostMapping("/actors")
    @Operation(summary = "Provision evaluation riders, restaurants, and customers (requires EVAL_MODE=true)")
    public ResponseEntity<CreateEvalActorsResponse> createActors(@Valid @RequestBody CreateEvalActorsRequest request) {
        return ResponseEntity.ok(evalActorService.createActors(request));
    }
}
