package com.neuralmap.backend.extraction;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

/**
 * Builds the prompt and the JSON schema for relationship extraction.
 * The model only sees the concepts of one chunk and may only use their ids
 * (the schema lists them as an enum), so it cannot point to concepts that don't exist.
 */
@Component
public class RelationshipPrompt {

    static final int MAX_RELATIONSHIPS = 8;

    private static final List<String> TYPES = Arrays.stream(RelationshipType.values())
            .map(RelationshipType::jsonValue)
            .toList();

    private static final String TYPE_LIST = Arrays.stream(RelationshipType.values())
            .map(type -> "- " + type.jsonValue() + ": " + type.meaning())
            .collect(Collectors.joining("\n"));

    private static final String TEMPLATE = """
            You find the relationships between concepts in a piece of lecture text for a study knowledge graph.
            List at most %d relationships, only between the concepts below, using their ids.
            Only add a relationship if the text states it or clearly shows it.
            Never connect two concepts just because they appear in the same text.
            Ignore headers, footers, page numbers and "Downloaded by" lines.

            Concepts (id: name):
            %s

            Relationship types (read as "source TYPE target"):
            %s

            Every relationship is read as a sentence: "source type target", e.g. "stack is_a data structure".
            The sentence must be true in exactly that direction; if it is only true the other way, swap source and target.

            For each relationship give:
            - source: the id of the first concept
            - type: one of the types above
            - target: the id of the second concept (different from source)
            - explanation: why they are connected, at most 20 words, based only on the text
            - evidence: one sentence or phrase copied exactly from the text that shows the connection,
              at most 25 words. Copy it word for word. Never shorten it with "..." and never add words.
            Keep the language of the text. If there are no clear relationships, return an empty list.

            Text from pages %d to %d:
            \"\"\"
            %s
            \"\"\"
            """;

    /** The full prompt for one chunk and the concepts found in it. */
    public String build(TextChunk chunk, List<Concept> concepts) {
        String conceptList = concepts.stream()
                .map(concept -> "- " + concept.id() + ": " + concept.name())
                .collect(Collectors.joining("\n"));
        return TEMPLATE.formatted(MAX_RELATIONSHIPS, conceptList, TYPE_LIST,
                chunk.startPage(), chunk.endPage(), chunk.text());
    }

    /** The JSON schema for the answer. Source and target may only be ids of the given concepts. */
    public Map<String, Object> schema(List<Concept> concepts) {
        List<String> ids = concepts.stream().map(Concept::id).toList();

        Map<String, Object> properties = new LinkedHashMap<>(); // keeps the field order for the model
        // sentence order: the model picks the type right after the source, before the target
        properties.put("source", Map.of("type", "string", "enum", ids));
        properties.put("type", Map.of("type", "string", "enum", TYPES));
        properties.put("target", Map.of("type", "string", "enum", ids));
        properties.put("explanation", Map.of("type", "string"));
        properties.put("evidence", Map.of("type", "string"));

        Map<String, Object> relationship = Map.of(
                "type", "object",
                "properties", properties,
                "required", List.of("source", "type", "target", "explanation", "evidence"));

        return Map.of(
                "type", "object",
                "properties", Map.of("relationships", Map.of(
                        "type", "array",
                        "maxItems", MAX_RELATIONSHIPS,
                        "items", relationship)),
                "required", List.of("relationships"));
    }
}
