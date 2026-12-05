package com.neuralmap.backend.extraction;

/**
 * A checked relationship between two existing concepts, ready to be drawn as an edge.
 *
 * @param id          unique and stable, e.g. "stack--is_a--data-structure"
 * @param source      id of an existing concept
 * @param target      id of an existing concept (never the same as source)
 * @param explanation written by the AI: an explanation, not a quote
 * @param evidence    a quote that really appears in the PDF, or null if the model's quote could not be found
 *                    (then the relationship is only inferred by the AI)
 * @param startPage   the page of the evidence; if evidence is null, the first page of the chunk
 * @param endPage     same as startPage when the evidence was found, otherwise the last page of the chunk
 */
public record Relationship(
        String id,
        String source,
        String target,
        RelationshipType type,
        String explanation,
        String evidence,
        int startPage,
        int endPage) {
}
