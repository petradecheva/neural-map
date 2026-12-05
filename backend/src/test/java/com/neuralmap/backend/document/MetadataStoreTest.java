package com.neuralmap.backend.document;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import tools.jackson.databind.json.JsonMapper;

class MetadataStoreTest {

    @TempDir
    Path tempDir;

    private final UUID id = UUID.randomUUID();

    private MetadataStore newStore() {
        return new MetadataStore(tempDir.toString(), JsonMapper.builder().build());
    }

    @Test
    void savedMetadataIsReadBackByANewStore() {
        newStore().save(id, new DocumentMetadata("Lecture 4 – Prospect Theory.pdf", 1234, "abc123"));

        assertEquals(new DocumentMetadata("Lecture 4 – Prospect Theory.pdf", 1234, "abc123"), newStore().find(id).orElseThrow());
    }

    @Test
    void fileWithoutFingerprintLoadsWithNull() throws Exception {
        Files.writeString(tempDir.resolve(id + ".meta.json"), "{\"fileName\":\"old.pdf\",\"sizeBytes\":5}");

        assertEquals(new DocumentMetadata("old.pdf", 5, null), newStore().find(id).orElseThrow());
    }

    @Test
    void missingFileGivesEmpty() {
        assertTrue(newStore().find(id).isEmpty());
    }

    @Test
    void brokenFileGivesEmpty() throws Exception {
        Files.writeString(tempDir.resolve(id + ".meta.json"), "not json");

        assertTrue(newStore().find(id).isEmpty());
    }
}
