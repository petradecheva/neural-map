package com.neuralmap.backend.document;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Repository;

/** The loaded documents, in memory. Also finds a document by the fingerprint of its PDF. */
@Repository
public class DocumentStore {
    private final Map<UUID, Document> documents = new ConcurrentHashMap<>();
    private final Map<UUID, String> hashById = new ConcurrentHashMap<>();

    public void save (Document doc){
        documents.put(doc.id(), doc);
    }

    /** Remembers the fingerprint of a saved document. */
    public void saveHash(UUID id, String hash) {
        hashById.put(id, hash);
    }

    public Optional<Document> find(UUID id){
        return Optional.ofNullable(documents.get(id));
    }

    /**
     * A document whose PDF has exactly this fingerprint. If there are several copies (uploaded before
     * duplicates were detected), any one of them.
     */
    public Optional<Document> findByHash(String hash) {
        return hashById.entrySet().stream()
                .filter(entry -> entry.getValue().equals(hash))
                .map(entry -> documents.get(entry.getKey()))
                .filter(doc -> doc != null)
                .findFirst();
    }

    /** A copy of all documents, so callers can't change the store. */
    public List<Document> findAll() {
        return List.copyOf(documents.values());
    }

    public void remove(UUID id) {
        documents.remove(id);
        hashById.remove(id);
    }

}
