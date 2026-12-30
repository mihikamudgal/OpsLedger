package com.opsledger.opsledger.knowledge.model;

import java.time.LocalDate;
import java.util.List;

public record PolicyDocument(
            String documentId,
            String title,
            LocalDate effectiveDate,
            String amends,
            List<PolicyChunk> chunks
    ) {
        public PolicyDocument {
            chunks = List.copyOf(chunks);
        }
    }

