package com.opsledger.opsledger.chaos;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/chaos")
@RequiredArgsConstructor
public class ChaosController {

    private final ChaosService chaosService;

    @GetMapping("/status")
    public ChaosService.ChaosStatus status() {
        return chaosService.status();
    }

    @PostMapping("/toggle")
    public ChaosService.ChaosStatus toggle(@RequestBody ToggleRequest request) {
        boolean next = request != null && request.enabled() != null
                ? request.enabled()
                : !chaosService.isEnabled();
        chaosService.setEnabled(next);
        return chaosService.status();
    }

    @PostMapping("/reset-counters")
    public ChaosService.ChaosStatus resetCounters() {
        chaosService.resetCounters();
        return chaosService.status();
    }

    public record ToggleRequest(Boolean enabled) {
    }
}
