package com.neuralmap.backend.extraction;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.neuralmap.backend.ai.AiClient;
import com.neuralmap.backend.document.PageText;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Second AI pass, after the concepts are known: for every chunk, ask which of the concepts
 * mentioned in it are related, then validate and merge the answers.
 * Relationships between concepts that never appear in the same chunk are not found (known limit).
 */
@Service
public class RelationshipExtractionService {

    private static final Logger log = LoggerFactory.getLogger(RelationshipExtractionService.class);

    /** More concepts make the prompt long and the answers worse. */
    static final int MAX_CONCEPTS_PER_CHUNK = 20;

    private final AiClient aiClient;
    private final RelationshipPrompt prompt;
    private final RelationshipValidator validator;
    private final JsonMapper jsonMapper;

    public RelationshipExtractionService(AiClient aiClient, RelationshipPrompt prompt,
                                         RelationshipValidator validator, JsonMapper jsonMapper) {
        this.aiClient = aiClient;
        this.prompt = prompt;
        this.validator = validator;
        this.jsonMapper = jsonMapper;
    }

    /**
     * Finds the relationships of one document. Chunks with fewer than 2 concepts are skipped without
     * asking the model. Broken JSON skips the chunk; an AiException stops the whole run.
     */
    public List<Relationship> extract(List<TextChunk> chunks, List<PageText> pages,
                                      List<Concept> concepts, ProgressListener progress) {
        Map<String, Relationship> byId = new LinkedHashMap<>();
        int asked = 0;
        int skipped = 0;
        int rejected = 0;
        int done = 0;

        for (TextChunk chunk : chunks) {
            List<Concept> inChunk = conceptsIn(chunk, concepts);
            if (inChunk.size() >= 2) {
                asked++;
                List<RawRelationship> raws = askModel(chunk, inChunk);
                if (raws == null) {
                    skipped++;
                } else {
                    for (RawRelationship raw : raws) {
                        var relationship = validator.validate(raw, inChunk, chunk, pages);
                        if (relationship.isPresent()) {
                            merge(byId, relationship.get());
                        } else {
                            rejected++;
                        }
                    }
                }
            }
            done++;
            progress.chunkDone(done, chunks.size());
        }

        log.info("Extracted {} relationships from {} chunks ({} asked, {} skipped, {} relationships rejected)",
                byId.size(), chunks.size(), asked, skipped, rejected);
        return new ArrayList<>(byId.values());
    }

    /**
     * The concepts that belong to this chunk: their source page is inside it, or their name appears in its text.
     * The name check also catches concepts that were merged with the same concept from another chunk.
     */
    static List<Concept> conceptsIn(TextChunk chunk, List<Concept> concepts) {
        String text = Evidence.normalize(chunk.text());
        return concepts.stream()
                .filter(concept -> (concept.startPage() >= chunk.startPage() && concept.startPage() <= chunk.endPage())
                        || text.contains(Evidence.normalize(concept.name())))
                .limit(MAX_CONCEPTS_PER_CHUNK)
                .toList();
    }

    /** Returns null if the answer was not valid JSON. */
    private List<RawRelationship> askModel(TextChunk chunk, List<Concept> concepts) {
        String json = aiClient.generate(prompt.build(chunk, concepts), prompt.schema(concepts));
        try {
            RawRelationshipResponse response = jsonMapper.readValue(json, RawRelationshipResponse.class);
            if (response == null || response.relationships() == null) {
                return List.of();
            }
            return response.relationships();
        } catch (JacksonException e) {
            log.warn("Pages {}-{}: the model returned invalid JSON for relationships, skipping this chunk: {}",
                    chunk.startPage(), chunk.endPage(), e.getOriginalMessage());
            return null;
        }
    }

    /**
     * Same id found twice: keep the first, unless only the new one has verified evidence.
     * The same type in the opposite direction ("A part_of B" and "B part_of A") contradicts the first one: dropped.
     */
    private void merge(Map<String, Relationship> byId, Relationship relationship) {
        String reverseId = relationship.target() + "--" + relationship.type().jsonValue() + "--" + relationship.source();
        if (relationship.type().directed() && byId.containsKey(reverseId)) {
            return;
        }
        Relationship existing = byId.get(relationship.id());
        if (existing == null || (existing.evidence() == null && relationship.evidence() != null)) {
            byId.put(relationship.id(), relationship);
        }
    }
}
