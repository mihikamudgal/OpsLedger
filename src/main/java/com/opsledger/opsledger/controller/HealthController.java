
package com.opsledger.opsledger.controller;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HealthController {

    private final ChatClient chatClient;

    public HealthController(ChatClient.Builder builder) {
        this.chatClient = builder.build();
    }

    @GetMapping("/api/health")
    public String health() {
        return "OpsLedger is running";
    }

    @GetMapping("/api/health/llm")
    public String testLlm() {
        return chatClient.prompt()
                .user("Reply with exactly: OpsLedger AI is ready")
                .call()
                .content();
    }
}
