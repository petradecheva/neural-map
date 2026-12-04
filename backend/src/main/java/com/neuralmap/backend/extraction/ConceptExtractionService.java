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
 * Runs concept extraction over all chunks of a document:
 * prompt -> AI model -> JSON -> validation -> merge duplicates.
 */
@Service
public class ConceptExtractionService {

    private static final Logger log = LoggerFactory.getLogger(ConceptExtractionService.class);

    private final AiClient aiClient;
    private final ConceptPrompt prompt;
    private final ConceptValidator validator;
    private final JsonMapper jsonMapper;

    public ConceptExtractionService(AiClient aiClient, ConceptPrompt prompt,
                                    ConceptValidator validator, JsonMapper jsonMapper) {
        this.aiClient = aiClient;
        this.prompt = prompt;
        this.validator = validator;
        this.jsonMapper = jsonMapper;
    }

    /**
     * Extracts the concepts of one document.
     * A chunk with broken JSON is skipped; if the AI itself fails (AiException), the whole run stops.
     */
    public List<Concept> extract(List<TextChunk> chunks, List<PageText> pages) {
        return extract(chunks, pages, ProgressListener.NONE);
    }

    /** Same as above, and reports after every chunk (skipped chunks count as done too). */
    public List<Concept> extract(List<TextChunk> chunks, List<PageText> pages, ProgressListener progress) {
        Map<String, Concept> byId = new LinkedHashMap<>();
        int skipped = 0;
        int rejected = 0;
        int done = 0;

        for (TextChunk chunk : chunks) {
            List<RawConcept> raws = askModel(chunk);
            if (raws == null) {
                skipped++;
            } else {
                for (RawConcept raw : raws) {
                    var concept = validator.validate(raw, chunk, pages);
                    if (concept.isPresent()) {
                        merge(byId, concept.get());
                    } else {
                        rejected++;
                    }
                }
            }
            done++;
            progress.chunkDone(done, chunks.size());
        }

        log.info("Extracted {} concepts from {} chunks ({} chunks skipped, {} concepts rejected)",
                byId.size(), chunks.size(), skipped, rejected);
        return new ArrayList<>(byId.values());
    }

    /** Asks the model about one chunk. Returns null if the answer was not valid JSON. */
    private List<RawConcept> askModel(TextChunk chunk) {
        String json = aiClient.generate(prompt.build(chunk), prompt.schema());
        try {
            RawConceptResponse response = jsonMapper.readValue(json, RawConceptResponse.class);
            if (response == null || response.concepts() == null) {
                return List.of();
            }
            return response.concepts();
        } catch (JacksonException e) {
            log.warn("Pages {}-{}: the model returned invalid JSON, skipping this chunk: {}",
                    chunk.startPage(), chunk.endPage(), e.getOriginalMessage());
            return null;
        }
    }

    /** Adds a concept, or replaces an earlier one with the same id if only the new one has evidence. */
    private void merge(Map<String, Concept> byId, Concept concept) {
        Concept existing = byId.get(concept.id());
        if (existing == null || (existing.evidence() == null && concept.evidence() != null)) {
            byId.put(concept.id(), concept);
        }
    }
}
