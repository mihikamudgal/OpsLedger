package com.opsledger.opsledger.knowledge.model;
import java.time.LocalDate;

    public record PolicyChunk(
            String documentId,
            String documentTitle,
            int sectionNumber,
            String sectionTitle,
            String content,
            LocalDate effectiveDate,
            String amends
    ) {

        public String citation() {
            return "[" + documentId + ":S" + sectionNumber + "]";
        }
    }

