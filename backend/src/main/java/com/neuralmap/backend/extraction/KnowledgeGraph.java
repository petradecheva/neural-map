package com.neuralmap.backend.extraction;

import java.util.List;

/** Everything extracted from one document: concepts are the nodes, relationships the edges. */
public record KnowledgeGraph(List<Concept> concepts, List<Relationship> relationships) {

    /** Never null lists, and unchangeable, so the graph is safe to share between threads. */
    public KnowledgeGraph {
        concepts = concepts == null ? List.of() : List.copyOf(concepts);
        relationships = relationships == null ? List.of() : List.copyOf(relationships);
    }
}
