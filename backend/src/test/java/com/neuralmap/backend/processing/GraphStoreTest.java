package com.neuralmap.backend.processing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.neuralmap.backend.extraction.Concept;
import com.neuralmap.backend.extraction.ConceptCategory;

import tools.jackson.databind.json.JsonMapper;

class ConceptStoreTest {

    @TempDir
    Path tempDir;

    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private final UUID id = UUID.randomUUID();

    private final List<Concept> concepts = List.of(
            new Concept("atomicity", "Atomicity", "All or nothing.", ConceptCategory.PRINCIPLE,
                    "all operations are rolled back", 2, 2),
            new Concept("isolation", "Isolation", "Transactions don't affect each other.", ConceptCategory.PRINCIPLE,
                    null, 3, 5));

    private ConceptStore newStore() {
        return new ConceptStore(tempDir.toString(), jsonMapper);
    }

    @Test
    void savedConceptsAreFoundAgain() {
        ConceptStore store = newStore();
        store.save(id, concepts);

        assertEquals(concepts, store.find(id).orElseThrow());
    }

    @Test
    void conceptsSurviveARestart() {
        newStore().save(id, concepts);

        // a new store on the same folder = the app after a restart (empty memory)
        assertEquals(concepts, newStore().find(id).orElseThrow());
    }

    @Test
    void savingWritesTheJsonFileAndNoTempFileIsLeft() throws Exception {
        newStore().save(id, concepts);

        Path file = tempDir.resolve(id + ".concepts.json");
        assertTrue(Files.exists(file));
        assertTrue(Files.readString(file).contains("\"atomicity\""));
        assertFalse(Files.exists(tempDir.resolve(id + ".concepts.json.tmp")));
    }

    @Test
    void unknownDocumentHasNoConcepts() {
        assertTrue(newStore().find(id).isEmpty());
    }

    @Test
    void brokenFileIsTreatedAsNoConcepts() throws Exception {
        Files.writeString(tempDir.resolve(id + ".concepts.json"), "{ this is not json");

        assertTrue(newStore().find(id).isEmpty());
    }

    @Test
    void savedListCannotBeChangedFromOutside() {
        ConceptStore store = newStore();
        store.save(id, new java.util.ArrayList<>(concepts));

        assertThrows(UnsupportedOperationException.class, () -> store.find(id).orElseThrow().clear());
    }
}
