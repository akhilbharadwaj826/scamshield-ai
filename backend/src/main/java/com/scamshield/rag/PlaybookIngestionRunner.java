package com.scamshield.rag;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.ResourcePatternResolver;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
public class PlaybookIngestionRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(PlaybookIngestionRunner.class);

    private final VectorStore vectorStore;
    private final ResourcePatternResolver resourceResolver;

    public PlaybookIngestionRunner(VectorStore vectorStore, ResourcePatternResolver resourceResolver) {
        this.vectorStore = vectorStore;
        this.resourceResolver = resourceResolver;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        Resource[] resources = resourceResolver.getResources("classpath:playbooks/*.md");
        if (resources.length == 0) {
            log.warn("No playbook Markdown files found under classpath:playbooks/*.md");
            return;
        }

        List<Document> documents = new ArrayList<>();
        for (Resource resource : resources) {
            String raw = resource.getContentAsString(StandardCharsets.UTF_8);
            ParsedPlaybook parsed = parseMarkdown(raw, resource.getFilename());
            String deterministicId = UUID.nameUUIDFromBytes(
                    parsed.slug().getBytes(StandardCharsets.UTF_8)
            ).toString();

            documents.add(new Document(deterministicId, parsed.body(), parsed.metadata()));
        }

        vectorStore.add(documents);
        log.info("Ingested/upserted {} cybercrime playbooks into vector_store", documents.size());
    }

    private ParsedPlaybook parseMarkdown(String raw, String filename) throws IOException {
        String normalized = raw.replace("\r\n", "\n").trim();
        Map<String, Object> metadata = new HashMap<>();
        String body = normalized;

        if (normalized.startsWith("---\n")) {
            int closingIndex = normalized.indexOf("\n---\n", 4);
            if (closingIndex > 0) {
                String frontmatter = normalized.substring(4, closingIndex);
                body = normalized.substring(closingIndex + 5).trim();

                for (String line : frontmatter.split("\n")) {
                    int colonIdx = line.indexOf(':');
                    if (colonIdx > 0) {
                        String key = line.substring(0, colonIdx).trim();
                        String value = line.substring(colonIdx + 1).trim();
                        if (!key.isEmpty() && !value.isEmpty()) {
                            metadata.put(key, value);
                        }
                    }
                }
            }
        }

        String fallbackSlug = filename != null && filename.endsWith(".md")
                ? filename.substring(0, filename.length() - 3)
                : UUID.randomUUID().toString();
        String slug = metadata.getOrDefault("slug", fallbackSlug).toString();
        metadata.put("slug", slug);
        metadata.putIfAbsent("source_file", filename != null ? filename : slug + ".md");

        return new ParsedPlaybook(slug, body, metadata);
    }

    private record ParsedPlaybook(String slug, String body, Map<String, Object> metadata) {
    }
}