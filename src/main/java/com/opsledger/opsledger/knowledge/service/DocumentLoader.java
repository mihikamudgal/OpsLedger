package com.opsledger.opsledger.knowledge.service;

import com.opsledger.opsledger.knowledge.model.PolicyChunk;
import com.opsledger.opsledger.knowledge.model.PolicyDocument;

import jakarta.annotation.PostConstruct;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.core.io.Resource;
import org.springframework.core.io.support.ResourcePatternResolver;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class DocumentLoader {

    private static final Logger log =
            LoggerFactory.getLogger(DocumentLoader.class);

    private static final Pattern SECTION_PATTERN =
            Pattern.compile(
                    "(?m)^## Section (\\d+) - ([^\\r\\n]+)"
            );

    private final ResourcePatternResolver resolver;

    private final List<PolicyDocument> documents =
            new ArrayList<>();

    private final List<PolicyChunk> chunks =
            new ArrayList<>();

    public DocumentLoader(ResourcePatternResolver resolver) {
        this.resolver = resolver;
    }

    @PostConstruct
    public void loadDocuments() throws IOException {

        Resource[] resources = resolver.getResources(
                "classpath*:policies/*.md"
        );

        if (resources.length < 11) {
            throw new IllegalStateException(
                    "Expected at least 11 policy files, found "
                            + resources.length
            );
        }

        Set<String> documentIds = new HashSet<>();

        for (Resource resource : resources) {

            String content;

            try (InputStream input = resource.getInputStream()) {
                content = new String(
                        input.readAllBytes(),
                        StandardCharsets.UTF_8
                );
            }

            PolicyDocument document = parseDocument(content);

            if (!documentIds.add(document.documentId())) {
                throw new IllegalStateException(
                        "Duplicate document ID: "
                                + document.documentId()
                );
            }

            documents.add(document);

            log.info(
                    "Loaded policy: {} | Sections: {}",
                    document.documentId(),
                    document.chunks().size()
            );
        }

        documents.sort(
                Comparator.comparing(PolicyDocument::documentId)
        );

        for (PolicyDocument document : documents) {
            chunks.addAll(document.chunks());
        }

        log.info(
                "Knowledge base ready: {} documents, {} chunks",
                documents.size(),
                chunks.size()
        );
    }

    private PolicyDocument parseDocument(String content) {

        String title = extractRequired(
                content, "(?m)^# ([^\\r\\n]+)"
        );

        String documentId = extractRequired(
                content, "(?m)^Document ID: ([^\\r\\n]+)"
        );

        LocalDate effectiveDate = LocalDate.parse(
                extractRequired(
                        content,
                        "(?m)^Effective Date: ([^\\r\\n]+)"
                )
        );

        String amends = extractOptional(
                content, "(?m)^Amends: ([^\\r\\n]+)"
        );

        List<PolicyChunk> documentChunks = new ArrayList<>();

        Matcher matcher = SECTION_PATTERN.matcher(content);

        List<Integer> starts = new ArrayList<>();
        List<Integer> bodyStarts = new ArrayList<>();
        List<Integer> sectionNumbers = new ArrayList<>();
        List<String> sectionTitles = new ArrayList<>();

        while (matcher.find()) {

            starts.add(matcher.start());
            bodyStarts.add(matcher.end());

            sectionNumbers.add(
                    Integer.parseInt(matcher.group(1))
            );

            sectionTitles.add(
                    matcher.group(2).trim()
            );
        }

        if (starts.isEmpty()) {
            throw new IllegalStateException(
                    "No sections found in " + documentId
            );
        }

        Set<Integer> seenSections = new HashSet<>();

        for (int i = 0; i < starts.size(); i++) {

            int end = (i + 1 < starts.size())
                    ? starts.get(i + 1)
                    : content.length();

            String sectionContent = content.substring(
                    bodyStarts.get(i), end
            ).trim();

            if (sectionContent.isBlank()
                    || !seenSections.add(sectionNumbers.get(i))) {
                throw new IllegalStateException(
                        "Empty or duplicate section in " + documentId
                );
            }

            PolicyChunk chunk = new PolicyChunk(
                    documentId,
                    title,
                    sectionNumbers.get(i),
                    sectionTitles.get(i),
                    sectionContent,
                    effectiveDate,
                    amends
            );

            documentChunks.add(chunk);
        }

        return new PolicyDocument(
                documentId,
                title,
                effectiveDate,
                amends,
                documentChunks
        );
    }

    private String extractRequired(
            String content, String regex
    ) {

        Matcher matcher =
                Pattern.compile(regex).matcher(content);

        if (matcher.find()) {
            return matcher.group(1).trim();
        }

        throw new IllegalStateException(
                "Missing required policy metadata: " + regex
        );
    }

    private String extractOptional(
            String content, String regex
    ) {

        Matcher matcher =
                Pattern.compile(regex).matcher(content);

        return matcher.find()
                ? matcher.group(1).trim()
                : "";
    }

    public List<PolicyDocument> getDocuments() {
        return List.copyOf(documents);
    }

    public List<PolicyChunk> getChunks() {
        return List.copyOf(chunks);
    }
}
