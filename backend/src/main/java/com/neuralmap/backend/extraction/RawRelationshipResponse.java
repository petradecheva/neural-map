package com.neuralmap.backend.extraction;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** The model's whole answer for one chunk. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RawRelationshipResponse(List<RawRelationship> relationships) {
}
