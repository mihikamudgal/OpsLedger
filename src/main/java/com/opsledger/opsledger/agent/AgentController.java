package com.opsledger.opsledger.agent;

import com.opsledger.opsledger.agent.AgentDtos.*;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/agent")
@RequiredArgsConstructor
public class AgentController {

    private final AgentService agentService;

    @PostMapping("/chat")
    public AgentChatResponse chat(@RequestBody AgentChatRequest request) {
        return agentService.chat(request);
    }

    @PostMapping("/proposals/{proposalId}/confirm")
    public ConfirmProposalResponse confirm(
            @PathVariable String proposalId,
            @RequestBody ConfirmProposalRequest request
    ) {
        return agentService.confirmProposal(proposalId, request);
    }

    @PostMapping("/proposals/{proposalId}/reject")
    public ProposalView reject(
            @PathVariable String proposalId,
            @RequestBody(required = false) RejectProposalRequest request
    ) {
        return agentService.rejectProposal(proposalId, request);
    }

    @GetMapping("/conversations/{conversationId}")
    public List<AgentService.ChatTurn> history(@PathVariable String conversationId) {
        return agentService.getHistory(conversationId);
    }
}
