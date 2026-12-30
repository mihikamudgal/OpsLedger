package com.opsledger.opsledger.knowledge.service;

import com.opsledger.opsledger.knowledge.model.PolicyChunk;
import com.opsledger.opsledger.knowledge.model.SearchResult;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
public class KeywordRetriever {

    private static final int DEFAULT_TOP_K = 5;
    private static final int MIN_SCORE = 2;

    private static final Set<String> STOP_WORDS = Set.of(
            "a", "an", "the", "is", "are", "was", "were",
            "be", "been", "being", "to", "of", "in",
            "on", "at", "for", "with", "by", "from",
            "what", "which", "who", "how", "when",
            "can", "could", "would", "should",
            "do", "does", "did", "have", "has",
            "had", "i", "me", "my", "you", "your",
            "it", "this", "that", "and", "or",
            "please", "tell", "about", "will"
    );

    private final DocumentLoader documentLoader;

    public KeywordRetriever(DocumentLoader documentLoader) {
        this.documentLoader = documentLoader;
    }

    public List<SearchResult> search(String query) {
        return search(query, DEFAULT_TOP_K);
    }

    public List<SearchResult> search(String query, int topK) {

        if (query == null || query.isBlank() || topK <= 0) {
            return List.of();
        }

        Set<String> queryTokens = tokenize(query);

        if (queryTokens.isEmpty()) {
            return List.of();
        }

        List<SearchResult> results = new ArrayList<>();

        for (PolicyChunk chunk : documentLoader.getChunks()) {

            int score = calculateScore(queryTokens, chunk);

            if (score >= MIN_SCORE) {
                results.add(new SearchResult(chunk, score));
            }
        }

        results.sort(
                Comparator.comparingInt(SearchResult::score)
                        .reversed()
                        .thenComparing(
                                result -> result.chunk().documentId()
                        )
                        .thenComparingInt(
                                result -> result.chunk().sectionNumber()
                        )
        );

        return results.stream()
                .limit(topK)
                .toList();
    }

    private int calculateScore(
            Set<String> queryTokens,
            PolicyChunk chunk
    ) {

        Set<String> sectionTokens =
                tokenize(chunk.sectionTitle());

        Set<String> documentTokens =
                tokenize(chunk.documentTitle());

        Set<String> contentTokens =
                tokenize(chunk.content());

        int score = 0;

        for (String token : queryTokens) {

            if (sectionTokens.contains(token)) {
                score += 5;
            }

            if (documentTokens.contains(token)) {
                score += 2;
            }

            if (contentTokens.contains(token)) {
                score += 1;
            }
        }

        return score;
    }

    private Set<String> tokenize(String text) {

        if (text == null || text.isBlank()) {
            return Set.of();
        }

        String normalized = text
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9\\s]", " ");

        Set<String> tokens = new HashSet<>();

        for (String word : normalized.split("\\s+")) {

            if (word.isBlank() || STOP_WORDS.contains(word)) {
                continue;
            }

            tokens.add(normalizeWord(word));
        }

        return tokens;
    }

    private String normalizeWord(String word) {

        if (word.length() > 4 && word.endsWith("ies")) {
            return word.substring(0, word.length() - 3) + "y";
        }

        if (word.length() > 3
                && word.endsWith("s")
                && !word.endsWith("ss")
                && !word.endsWith("us")
                && !word.endsWith("is")) {

            return word.substring(0, word.length() - 1);
        }

        return word;
    }
}

