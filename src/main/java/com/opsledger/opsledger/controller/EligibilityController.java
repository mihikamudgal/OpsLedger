package com.opsledger.opsledger.controller;

import com.opsledger.opsledger.dto.EligibilityRequest;
import com.opsledger.opsledger.dto.EligibilityResponse;
import com.opsledger.opsledger.tools.EligibilityTool;

import lombok.RequiredArgsConstructor;

import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/test/tools")
@RequiredArgsConstructor
@Profile("dev")
public class EligibilityController {

    private final EligibilityTool eligibilityTool;

    @PostMapping("/eligibility")
    public EligibilityResponse checkEligibility(
            @RequestBody EligibilityRequest request
    ) {

        return eligibilityTool
                .checkRefundEligibility(request);
    }
}