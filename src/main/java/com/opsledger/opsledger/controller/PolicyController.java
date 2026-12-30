package com.opsledger.opsledger.controller;

import com.opsledger.opsledger.dto.PolicyRequest;
import com.opsledger.opsledger.dto.PolicyResponse;
import com.opsledger.opsledger.knowledge.rag.RagService;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/policy")
public class PolicyController {

    private final RagService ragService;

    public PolicyController(RagService ragService) {
        this.ragService = ragService;
    }

    @PostMapping("/ask")
    public ResponseEntity<PolicyResponse> ask(
            @RequestBody PolicyRequest request
    ) {

        if (request == null
                || request.question() == null
                || request.question().isBlank()
                || request.question().length() > 4000) {

            return ResponseEntity.badRequest().body(
                    new PolicyResponse(
                            "Provide a valid question of "
                                    + "up to 4000 characters.",
                            List.of(),
                            "ERROR"
                    )
            );
        }

        PolicyResponse response =
                ragService.answer(request.question());

        if ("ERROR".equals(response.status())) {
            return ResponseEntity.status(503).body(response);
        }

        return ResponseEntity.ok(response);
    }
}

