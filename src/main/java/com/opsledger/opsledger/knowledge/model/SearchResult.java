package com.opsledger.opsledger.knowledge.model;

public record SearchResult(
        PolicyChunk chunk,
        int score
) {
}

