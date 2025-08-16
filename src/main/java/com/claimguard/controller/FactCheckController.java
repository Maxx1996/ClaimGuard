package com.claimguard.controller;

import com.claimguard.dto.FactCheckResult;
import com.claimguard.dto.FactCheckRequest;
import com.claimguard.service.FactCheckService;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api")
public class FactCheckController {

    private final FactCheckService service;
    public FactCheckController(FactCheckService service) { this.service = service; }

    @PostMapping(value = "/fact-check", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public Mono<FactCheckResult> factCheck(@Valid @RequestBody FactCheckRequest req) {
        return service.handle(req);
    }

    @GetMapping("/health")
    public Mono<String> health() { return Mono.just("ok"); }
}
