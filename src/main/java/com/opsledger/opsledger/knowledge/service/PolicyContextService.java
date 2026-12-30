package com.opsledger.opsledger.knowledge.service;

import com.opsledger.opsledger.knowledge.model.PolicyChunk;
import com.opsledger.opsledger.knowledge.model.SearchResult;

import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class PolicyContextService {

    private final KeywordRetriever keywordRetriever;
    private final DocumentLoader documentLoader;


    private static final List<List<String>> RELATED_GROUPS =
            List.of(

                    // Restocking fee conflict
                    List.of(
                            "REF-01:2",
                            "ADD-01:1",
                            "ADD-01:2",
                            "TIER-01:3"
                    ),

                    // Return window conflict
                    List.of(
                            "RET-01:1",
                            "TIER-01:1",
                            "TIER-01:2"
                    ),

                    // Cancellation conflict
                    List.of(
                            "CAN-01:2",
                            "REG-01:1",
                            "REG-01:2",
                            "REG-01:3"
                    )
            );

    private void includeAmendments(
            Map<String, PolicyChunk> selected
    ) {

        Set<String> retrievedDocumentIds = selected.values()
                .stream()
                .map(PolicyChunk::documentId)
                .collect(Collectors.toSet());

        for (PolicyChunk chunk : documentLoader.getChunks()) {

            if (chunk.amends() == null
                    || chunk.amends().isBlank()) {
                continue;
            }

            String amendedDocumentId =
                    chunk.amends().trim().split("\\s+")[0];

            if (retrievedDocumentIds.contains(amendedDocumentId)) {

                selected.putIfAbsent(
                        chunkKey(chunk),
                        chunk
                );
            }
        }
    }

    public PolicyContextService(
            KeywordRetriever keywordRetriever,
            DocumentLoader documentLoader
    ) {
        this.keywordRetriever = keywordRetriever;
        this.documentLoader = documentLoader;
    }

    public List<PolicyChunk> retrieveContext(String query) {

        List<SearchResult> results =
                keywordRetriever.search(query);

        if (results.isEmpty()) {
            return List.of();
        }

        Map<String, PolicyChunk> selected =
                new LinkedHashMap<>();

        // Step 1: Add original retrieval results
        for (SearchResult result : results) {
            PolicyChunk chunk = result.chunk();
            selected.put(chunkKey(chunk), chunk);
        }
        // Include amendments associated with retrieved documents
        includeAmendments(selected);

        // Step 2: Expand related policy groups
        for (List<String> group : RELATED_GROUPS) {

            boolean relevant = group.stream()
                    .anyMatch(selected::containsKey);

            if (relevant) {
                for (String key : group) {
                    addChunk(selected, key);
                }
            }
        }

        // Step 3: Include relevant safety rules
        boolean financialOperation = selected.values()
                .stream()
                .anyMatch(chunk -> List.of(
                        "REF-01",
                        "CAN-01",
                        "ADD-01",
                        "PAY-01",
                        "FRAUD-01"
                ).contains(chunk.documentId()));

        if (financialOperation) {
            addChunk(selected, "FRAUD-01:1");
            addChunk(selected, "FRAUD-01:4");
            addChunk(selected, "PAY-01:1");
            addChunk(selected, "PAY-01:2");
            addChunk(selected, "PAY-01:3");
            addChunk(selected, "PAY-01:4");
        }

        return List.copyOf(selected.values());
    }

    private void addChunk(
            Map<String, PolicyChunk> selected,
            String key
    ) {

        for (PolicyChunk chunk : documentLoader.getChunks()) {

            if (chunkKey(chunk).equals(key)) {
                selected.putIfAbsent(key, chunk);
                return;
            }
        }

        throw new IllegalStateException(
                "Missing related policy section: " + key
        );
    }

    private String chunkKey(PolicyChunk chunk) {
        return chunk.documentId()
                + ":"
                + chunk.sectionNumber();
    }

    public String buildContext(List<PolicyChunk> chunks) {

        StringBuilder context = new StringBuilder();

        for (PolicyChunk chunk : chunks) {

            context.append("Citation: ")
                    .append(chunk.citation())
                    .append("\n");

            context.append("Document: ")
                    .append(chunk.documentTitle())
                    .append("\n");

            context.append("Section: ")
                    .append(chunk.sectionTitle())
                    .append("\n");

            context.append("Effective Date: ")
                    .append(chunk.effectiveDate())
                    .append("\n");

            if (chunk.amends() != null
                    && !chunk.amends().isBlank()) {

                context.append("Amends: ")
                        .append(chunk.amends())
                        .append("\n");
            }

            context.append("Content:\n")
                    .append(chunk.content())
                    .append("\n");

            context.append("--------------------\n");
        }

        return context.toString();
    }
}
