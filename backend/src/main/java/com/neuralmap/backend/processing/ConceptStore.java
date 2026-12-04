package com.neuralmap.backend.processing;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Repository;

import com.neuralmap.backend.extraction.Concept;

/** The extracted concepts of each document, in memory (saved to disk in step 4d). */
@Repository
public class ConceptStore {

    private final Map<UUID, List<Concept>> concepts = new ConcurrentHashMap<>();

    public void save(UUID documentId, List<Concept> list) {
        concepts.put(documentId, List.copyOf(list)); // an unchangeable copy, safe to share between threads
    }

    public Optional<List<Concept>> find(UUID documentId) {
        return Optional.ofNullable(concepts.get(documentId));
    }
}
