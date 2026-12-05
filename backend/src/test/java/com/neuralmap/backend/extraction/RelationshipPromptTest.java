package com.neuralmap.backend.extraction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class RelationshipPromptTest {

    private final RelationshipPrompt prompt = new RelationshipPrompt();

    private final List<Concept> concepts = List.of(
            new Concept("stack", "Stack", "LIFO list.", ConceptCategory.DATA_STRUCTURE, null, 1, 1),
            new Concept("data-structure", "Data Structure", "Way to store data.", ConceptCategory.DEFINITION, null, 1, 1));

    @Test
    void promptListsTheConceptsTheTypesAndTheText() {
        String text = prompt.build(new TextChunk(3, 4, "A stack is a data structure."), concepts);

        assertTrue(text.contains("- stack: Stack"));
        assertTrue(text.contains("- data-structure: Data Structure"));
        assertTrue(text.contains("- depends_on: "));
        assertTrue(text.contains("Text from pages 3 to 4"));
        assertTrue(text.contains("A stack is a data structure."));
    }

    @Test
    @SuppressWarnings("unchecked")
    void schemaOnlyAllowsTheGivenConceptIdsAndKnownTypes() {
        Map<String, Object> schema = prompt.schema(concepts);

        Map<String, Object> array = (Map<String, Object>) ((Map<String, Object>) schema.get("properties")).get("relationships");
        Map<String, Object> fields = (Map<String, Object>) ((Map<String, Object>) array.get("items")).get("properties");

        assertEquals(RelationshipPrompt.MAX_RELATIONSHIPS, array.get("maxItems"));
        assertEquals(List.of("stack", "data-structure"), ((Map<String, Object>) fields.get("source")).get("enum"));
        assertEquals(List.of("stack", "data-structure"), ((Map<String, Object>) fields.get("target")).get("enum"));
        assertEquals(8, ((List<?>) ((Map<String, Object>) fields.get("type")).get("enum")).size());
        assertEquals(List.of("source", "type", "target", "explanation", "evidence"), List.copyOf(fields.keySet()));
    }
}
