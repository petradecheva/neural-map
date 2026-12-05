package com.neuralmap.backend.processing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.neuralmap.backend.extraction.Concept;
import com.neuralmap.backend.extraction.ConceptCategory;
import com.neuralmap.backend.extraction.KnowledgeGraph;
import com.neuralmap.backend.extraction.Relationship;
import com.neuralmap.backend.extraction.RelationshipType;

import tools.jackson.databind.json.JsonMapper;

class GraphStoreTest {

    @TempDir
    Path tempDir;

    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private final UUID id = UUID.randomUUID();

    private final List<Concept> concepts = List.of(
            new Concept("atomicity", "Atomicity", "All or nothing.", ConceptCategory.PRINCIPLE,
                    "all operations are rolled back", 2, 2),
            new Concept("transaction", "Transaction", "A unit of work.", ConceptCategory.DEFINITION,
                    null, 3, 5));
    private final List<Relationship> relationships = List.of(
            new Relationship("atomicity--part_of--transaction", "atomicity", "transaction", RelationshipType.PART_OF,
                    "Atomicity is one of the transaction properties.", null, 2, 3));
    private final KnowledgeGraph graph = new KnowledgeGraph(concepts, relationships);

    private GraphStore newStore() {
        return new GraphStore(tempDir.toString(), jsonMapper);
    }

    @Test
    void savedGraphIsFoundAgain() {
        GraphStore store = newStore();
        store.save(id, graph);

        assertEquals(graph, store.find(id).orElseThrow());
    }

    @Test
    void graphSurvivesARestart() {
        newStore().save(id, graph);

        // a new store on the same folder = the app after a restart (empty memory)
        assertEquals(graph, newStore().find(id).orElseThrow());
    }

    @Test
    void savingWritesTheJsonFileAndNoTempFileIsLeft() throws Exception {
        newStore().save(id, graph);

        Path file = tempDir.resolve(id + ".concepts.json");
        assertTrue(Files.exists(file));
        assertTrue(Files.readString(file).contains("\"atomicity--part_of--transaction\""));
        assertFalse(Files.exists(tempDir.resolve(id + ".concepts.json.tmp")));
    }

    @Test
    void fileFromBeforeRelationshipsExistedLoadsWithNoRelationships() throws Exception {
        Files.writeString(tempDir.resolve(id + ".concepts.json"), """
                {"concepts":[{"id":"atomicity","name":"Atomicity","definition":"All or nothing.",
                  "category":"PRINCIPLE","evidence":null,"startPage":1,"endPage":1}]}
                """);

        KnowledgeGraph loaded = newStore().find(id).orElseThrow();

        assertEquals("atomicity", loaded.concepts().get(0).id());
        assertEquals(List.of(), loaded.relationships());
    }

    @Test
    void deleteRemovesTheFileAndTheCachedGraph() {
        GraphStore store = newStore();
        store.save(id, graph);

        store.delete(id);

        assertFalse(Files.exists(tempDir.resolve(id + ".concepts.json")));
        assertTrue(store.find(id).isEmpty());
        store.delete(id); // deleting again does nothing
    }

    @Test
    void unknownDocumentHasNoGraph() {
        assertTrue(newStore().find(id).isEmpty());
    }

    @Test
    void brokenFileIsTreatedAsNoGraph() throws Exception {
        Files.writeString(tempDir.resolve(id + ".concepts.json"), "{ this is not json");

        assertTrue(newStore().find(id).isEmpty());
    }

    @Test
    void savedListsCannotBeChangedFromOutside() {
        List<Concept> changeable = new ArrayList<>(concepts);
        GraphStore store = newStore();
        store.save(id, new KnowledgeGraph(changeable, relationships));
        changeable.clear(); // changing the original list must not change the saved graph

        KnowledgeGraph saved = store.find(id).orElseThrow();
        assertEquals(2, saved.concepts().size());
        assertThrows(UnsupportedOperationException.class, () -> saved.concepts().clear());
    }
}
