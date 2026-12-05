package com.neuralmap.backend.processing;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Repository;

import com.neuralmap.backend.exception.DocumentStorageException;
import com.neuralmap.backend.extraction.Concept;
import com.neuralmap.backend.storage.JsonFiles;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * The extracted concepts of each document. Saved as <id>.concepts.json next to the PDF,
 * so they survive a restart, and kept in memory once loaded.
 */
@Repository
public class ConceptStore {

    private static final Logger log = LoggerFactory.getLogger(ConceptStore.class);

    /** The shape of the JSON file. A wrapper object, so more fields (e.g. relationships) can be added later. */
    record SavedConcepts(List<Concept> concepts) {
    }

    private final Path uploadDir;
    private final JsonMapper jsonMapper;
    private final Map<UUID, List<Concept>> cache = new ConcurrentHashMap<>();

    public ConceptStore(@Value("${app.upload-dir}") String uploadDir, JsonMapper jsonMapper) {
        this.uploadDir = Path.of(uploadDir);
        this.jsonMapper = jsonMapper;
    }

    /** Saves to disk first, then to memory, so memory never has results that the disk doesn't. */
    public void save(UUID documentId, List<Concept> list) {
        List<Concept> copy = List.copyOf(list); // unchangeable, safe to share between threads
        try {
            JsonFiles.write(jsonMapper, file(documentId), new SavedConcepts(copy));
        } catch (IOException | JacksonException e) {
            throw new DocumentStorageException("There is a problem saving the concepts.", e);
        }
        cache.put(documentId, copy);
    }

    /** From memory, or from the file on disk (e.g. after a restart). Empty if there are no saved concepts. */
    public Optional<List<Concept>> find(UUID documentId) {
        List<Concept> cached = cache.get(documentId);
        if (cached != null) {
            return Optional.of(cached);
        }
        Optional<List<Concept>> loaded = load(documentId);
        loaded.ifPresent(concepts -> cache.put(documentId, concepts));
        return loaded;
    }

    private Optional<List<Concept>> load(UUID documentId) {
        Path file = file(documentId);
        if (!Files.exists(file)) {
            return Optional.empty();
        }
        try {
            SavedConcepts saved = JsonFiles.read(jsonMapper, file, SavedConcepts.class);
            return Optional.of(saved.concepts() == null ? List.of() : List.copyOf(saved.concepts()));
        } catch (IOException | JacksonException e) {
            log.warn("Could not read {}: {}", file, e.getMessage());
            return Optional.empty();
        }
    }

    private Path file(UUID documentId) {
        return uploadDir.resolve(documentId + ".concepts.json");
    }
}
