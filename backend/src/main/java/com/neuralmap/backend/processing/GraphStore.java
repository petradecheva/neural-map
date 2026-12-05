package com.neuralmap.backend.processing;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Repository;

import com.neuralmap.backend.exception.DocumentStorageException;
import com.neuralmap.backend.extraction.KnowledgeGraph;
import com.neuralmap.backend.storage.JsonFiles;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * The knowledge graph (concepts + relationships) of each document, kept in memory once loaded.
 * Saved as <id>.concepts.json next to the PDF. The file name stays the same as before step 6, so files
 * saved before relationships existed still load (their relationship list is simply empty).
 */
@Repository
public class GraphStore {

    private static final Logger log = LoggerFactory.getLogger(GraphStore.class);

    private final Path uploadDir;
    private final JsonMapper jsonMapper;
    private final Map<UUID, KnowledgeGraph> cache = new ConcurrentHashMap<>();

    public GraphStore(@Value("${app.upload-dir}") String uploadDir, JsonMapper jsonMapper) {
        this.uploadDir = Path.of(uploadDir);
        this.jsonMapper = jsonMapper;
    }

    /** Saves to disk first, then to memory, so memory never has results that the disk doesn't. */
    public void save(UUID documentId, KnowledgeGraph graph) {
        try {
            JsonFiles.write(jsonMapper, file(documentId), graph);
        } catch (IOException | JacksonException e) {
            throw new DocumentStorageException("There is a problem saving the knowledge graph.", e);
        }
        cache.put(documentId, graph);
    }

    /** From memory, or from the file on disk (e.g. after a restart). Empty if nothing is saved. */
    public Optional<KnowledgeGraph> find(UUID documentId) {
        KnowledgeGraph cached = cache.get(documentId);
        if (cached != null) {
            return Optional.of(cached);
        }
        Optional<KnowledgeGraph> loaded = load(documentId);
        loaded.ifPresent(graph -> cache.put(documentId, graph));
        return loaded;
    }

    /** Deletes the saved graph from disk and memory. Nothing happens if there is none. */
    public void delete(UUID documentId) {
        try {
            Files.deleteIfExists(file(documentId));
        } catch (IOException e) {
            throw new DocumentStorageException("There is a problem deleting the knowledge graph.", e);
        }
        cache.remove(documentId);
    }

    private Optional<KnowledgeGraph> load(UUID documentId) {
        Path file = file(documentId);
        if (!Files.exists(file)) {
            return Optional.empty();
        }
        try {
            return Optional.of(JsonFiles.read(jsonMapper, file, KnowledgeGraph.class));
        } catch (IOException | JacksonException e) {
            log.warn("Could not read {}: {}", file, e.getMessage());
            return Optional.empty();
        }
    }

    private Path file(UUID documentId) {
        return uploadDir.resolve(documentId + ".concepts.json");
    }
}
