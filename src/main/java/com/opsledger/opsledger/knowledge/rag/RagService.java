package com.opsledger.opsledger.knowledge.rag;

import com.opsledger.opsledger.dto.PolicyResponse;
import com.opsledger.opsledger.knowledge.model.PolicyChunk;
import com.opsledger.opsledger.knowledge.service.PolicyContextService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class RagService {

    private static final Logger log =
            LoggerFactory.getLogger(RagService.class);

    private static final Pattern CITATION_PATTERN =
            Pattern.compile(
                    "\\[[A-Z]+-\\d+:S\\d+\\]"
            );

    private final ChatClient chatClient;
    private final PolicyContextService policyContextService;

    public RagService(
            ChatClient.Builder builder,
            PolicyContextService policyContextService
    ) {
        this.chatClient = builder.build();
        this.policyContextService = policyContextService;
    }

    public PolicyResponse answer(String question) {

        // Step 1: Retrieve policy evidence
        List<PolicyChunk> chunks =
                policyContextService.retrieveContext(question);
        log.info("Retrieved citations: {}",
                chunks.stream()
                        .map(PolicyChunk::citation)
                        .toList()
        );

        // Step 2: Abstain if no evidence exists
        if (chunks.isEmpty()) {
            log.warn("ESCALATION_REASON: NO_RETRIEVED_CONTEXT");
            return escalate();
        }

        // Step 3: Build formatted context
        String context =
                policyContextService.buildContext(chunks);

        // Step 4: Construct the user message
        String userPrompt = """
                Current date: %s

                BEGIN POLICY EVIDENCE
                %s
                END POLICY EVIDENCE

                BEGIN USER QUESTION
                %s
                END USER QUESTION
                FINAL ANSWER CHECK:
                
                Before producing the final answer, identify whether
                the question involves a general rule overridden by
                an amendment, account-tier rule, or regional exception.
                
                If it does, explicitly explain and cite both the
                original rule and the applicable overriding rule.
                
                Check that both citations appear in the final answer.
                Use only the supplied policy evidence.
                """.formatted(
                LocalDate.now(ZoneId.of("Asia/Kolkata")),
                context,
                question
        );

        try {

            // Step 5: Generate an answer
            String answer = chatClient.prompt()
                    .system(RagPrompt.SYSTEM_PROMPT)
                    .user(userPrompt)
                    .call()
                    .content();
            log.info("Raw LLM response: {}", answer);

            // Step 6: Handle unsupported answers
            if (answer == null
                    || answer.isBlank()
                    || answer.trim().equalsIgnoreCase("ABSTAIN")) {

                log.warn("ESCALATION_REASON: MODEL_ABSTENTION_OR_EMPTY");

                return escalate();
            }

            // Step 7: Extract generated citations
            List<String> citations =
                    extractCitations(answer);

            // Step 8: Validate generated citations
            if (!validateCitations(citations, chunks)) {

                log.warn("ESCALATION_REASON: INVALID_CITATIONS");

                log.warn("Generated citations: {}", citations);

                log.warn("Allowed citations: {}",
                        chunks.stream()
                                .map(PolicyChunk::citation)
                                .toList()
                );

                return escalate();
            }

            // Step 9: Return the validated response
            return new PolicyResponse(
                    answer,
                    citations,
                    "ANSWERED"
            );

        } catch (Exception exception) {

            log.error(
                    "RAG inference failed: {}",
                    exception.getClass().getSimpleName()
            );

            return new PolicyResponse(
                    "The policy assistant is temporarily "
                            + "unavailable. Please retry or "
                            + "contact human support.",
                    List.of(),
                    "ERROR"
            );
        }
    }

    private List<String> extractCitations(String answer) {

        Matcher matcher =
                CITATION_PATTERN.matcher(answer);

        Set<String> citations =
                new LinkedHashSet<>();

        while (matcher.find()) {
            citations.add(matcher.group());
        }

        return List.copyOf(citations);
    }

    private boolean validateCitations(
            List<String> citations,
            List<PolicyChunk> chunks
    ) {

        if (citations.isEmpty()) {
            return false;
        }

        Set<String> allowedCitations = chunks.stream()
                .map(PolicyChunk::citation)
                .collect(Collectors.toSet());

        return allowedCitations.containsAll(citations);
    }

    private PolicyResponse escalate() {

        return new PolicyResponse(
                RagPrompt.ABSTENTION,
                List.of(),
                "ESCALATED"
        );
    }
}
