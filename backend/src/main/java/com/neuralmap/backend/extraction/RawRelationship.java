package com.neuralmap.backend.extraction;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** One relationship exactly as the model returned it: not checked yet, any field can be missing. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RawRelationship(String source, String target, String type, String explanation, String evidence) {
}
