package com.neuralmap.backend.extraction;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/** The whole JSON answer of the model: {"concepts": [ ... ]}. Used to read it with Jackson. */
// Extra fields in the model's JSON are ignored instead of failing the whole chunk.
@JsonIgnoreProperties(ignoreUnknown = true)
public record RawConceptResponse(List<RawConcept> concepts) {
}
