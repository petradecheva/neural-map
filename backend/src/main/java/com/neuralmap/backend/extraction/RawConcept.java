package com.neuralmap.backend.extraction;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * One concept exactly as the model returned it. Nothing here is trusted yet:
 * every field can be missing, empty or wrong until ConceptValidator has checked it.
 */
// Extra fields in the model's JSON are ignored instead of failing the whole chunk.
@JsonIgnoreProperties(ignoreUnknown = true)
public record RawConcept(String name, String definition, String category, String evidence) {
}
