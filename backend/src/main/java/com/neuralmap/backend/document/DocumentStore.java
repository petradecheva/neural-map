package com.neuralmap.backend.document;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Repository;

@Repository
public class DocumentStore {
    private final Map<UUID, Document> documents = new ConcurrentHashMap<>();
    public void save (Document doc){
        documents.put(doc.id(), doc);
    }

    public Optional<Document> find(UUID id){
        return Optional.ofNullable(documents.get(id));
    }

    /** A copy of all documents, so callers can't change the store. */
    public List<Document> findAll() {
        return List.copyOf(documents.values());
    }

    public void remove(UUID id) {
        documents.remove(id);
    }

}
