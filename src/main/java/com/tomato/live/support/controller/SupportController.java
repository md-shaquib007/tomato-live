package com.tomato.live.support.controller;

import com.tomato.live.common.security.AuthenticatedUser;
import com.tomato.live.support.dto.SupportDtos.SupportAskRequest;
import com.tomato.live.support.dto.SupportDtos.SupportAskResponse;
import com.tomato.live.support.service.SupportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/support")
@Tag(name = "AI Support", description = "Grounded order support using live database & Redis tools")
public class SupportController {

    private final SupportService supportService;

    public SupportController(SupportService supportService) {
        this.supportService = supportService;
    }

    @PostMapping("/ask")
    @Operation(summary = "Ask a grounded support question about an order")
    public ResponseEntity<SupportAskResponse> ask(
            @Valid @RequestBody SupportAskRequest request,
            @AuthenticationPrincipal AuthenticatedUser caller) {
        return ResponseEntity.ok(supportService.ask(request, caller));
    }
}
