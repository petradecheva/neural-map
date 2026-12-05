package com.neuralmap.backend.chat;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

/** Builds the prompt and the JSON schema for answering a question. */
@Component
public class ChatPrompt {

    static final int MAX_WORDS = 150;

    private static final String TEMPLATE = """
            You answer a student's question about their lecture material.
            Use ONLY the passages below. Do not use outside knowledge and do not invent facts.
            If the passages do not answer the question, set "supported" to false and say briefly that
            the document does not cover it.
            Answer in at most %d words, in simple and clear language, in the language of the question.
            In "pages" list the page numbers of the passages you used.
            %s
            Passages from the document:
            %s

            Question: %s
            """;

    private static final Map<String, Object> SCHEMA = buildSchema();

    public String build(String question, ChatContext context) {
        StringBuilder about = new StringBuilder();
        if (context.concept() != null) {
            about.append("\nThe question is about the concept \"").append(context.concept().name()).append("\": ")
                    .append(context.concept().definition()).append('\n');
            if (!context.relationships().isEmpty()) {
                about.append("Its relationships in the knowledge graph:\n");
                context.relationships().forEach(sentence -> about.append("- ").append(sentence).append('\n'));
            }
        }
        String passages = context.passages().stream()
                .map(page -> "[Page " + page.pageNumber() + "]\n" + page.text().strip())
                .collect(Collectors.joining("\n\n"));
        return TEMPLATE.formatted(MAX_WORDS, about, passages, question);
    }

    public Map<String, Object> schema() {
        return SCHEMA;
    }

    private static Map<String, Object> buildSchema() {
        // "supported" first: the model decides if the passages are enough before it writes the answer
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("supported", Map.of("type", "boolean"));
        properties.put("answer", Map.of("type", "string"));
        properties.put("pages", Map.of("type", "array", "items", Map.of("type", "integer")));
        return Map.of(
                "type", "object",
                "properties", properties,
                "required", List.of("supported", "answer", "pages"));
    }
}
