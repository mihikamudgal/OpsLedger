package com.opsledger.opsledger.controller;

import com.opsledger.opsledger.knowledge.model.PolicyChunk;
import com.opsledger.opsledger.knowledge.model.SearchResult;
import com.opsledger.opsledger.knowledge.service.KeywordRetriever;
import com.opsledger.opsledger.knowledge.service.PolicyContextService;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/knowledge")
public class RetrievalController {

    private final KeywordRetriever keywordRetriever;
    private final PolicyContextService policyContextService;

    public RetrievalController(
            KeywordRetriever keywordRetriever,
            PolicyContextService policyContextService
    ) {
        this.keywordRetriever = keywordRetriever;
        this.policyContextService = policyContextService;
    }

    @GetMapping("/search")
    public List<SearchResult> search(
            @RequestParam String query
    ) {
        return keywordRetriever.search(query);
    }

    @GetMapping("/context")
    public List<PolicyChunk> context(
            @RequestParam String query
    ) {
        return policyContextService.retrieveContext(query);
    }

    @GetMapping("/formatted-context")
    public String formattedContext(
            @RequestParam String query
    ) {

        List<PolicyChunk> chunks =
                policyContextService.retrieveContext(query);

        return policyContextService.buildContext(chunks);
    }
}