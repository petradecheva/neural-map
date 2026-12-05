package com.neuralmap.backend.extraction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.neuralmap.backend.document.PageText;

class RelationshipValidatorTest {

    private final RelationshipValidator validator = new RelationshipValidator();

    private final List<Concept> concepts = List.of(
            new Concept("stack", "Stack", "LIFO list.", ConceptCategory.DATA_STRUCTURE, null, 2, 2),
            new Concept("data-structure", "Data Structure", "Way to store data.", ConceptCategory.DEFINITION, null, 2, 2),
            new Concept("queue", "Queue", "FIFO list.", ConceptCategory.DATA_STRUCTURE, null, 3, 3));

    private final List<PageText> pages = List.of(
            new PageText(2, "A stack is a simple\ndata structure that works LIFO.", false),
            new PageText(3, "A queue is the opposite of a stack.", false));

    private final TextChunk chunk = new TextChunk(2, 3, "unused");

    private Optional<Relationship> validate(String source, String target, String type, String explanation, String evidence) {
        return validator.validate(new RawRelationship(source, target, type, explanation, evidence), concepts, chunk, pages);
    }

    @Test
    void validRelationshipGetsIdTypeAndEvidencePage() {
        Relationship r = validate("stack", "data-structure", "is_a", " A stack is a kind of data structure. ",
                "A stack is a simple data structure").orElseThrow();

        assertEquals(new Relationship("stack--is_a--data-structure", "stack", "data-structure", RelationshipType.IS_A,
                "A stack is a kind of data structure.", "A stack is a simple data structure", 2, 2), r);
    }

    @Test
    void conceptNamesInsteadOfIdsAreAccepted() {
        Relationship r = validate("Stack", "Data Structure", "is_a", "Explained.", null).orElseThrow();

        assertEquals("stack", r.source());
        assertEquals("data-structure", r.target());
    }

    @Test
    void unknownConceptIsRejected() {
        assertTrue(validate("stack", "heap", "is_a", "Explained.", null).isEmpty());
        assertTrue(validate("heap", "stack", "is_a", "Explained.", null).isEmpty());
    }

    @Test
    void relationshipToItselfIsRejected() {
        assertTrue(validate("stack", "Stack", "related_to", "Explained.", null).isEmpty());
    }

    @Test
    void missingFieldsAreRejected() {
        assertTrue(validate(null, "stack", "is_a", "Explained.", null).isEmpty());
        assertTrue(validate("queue", " ", "is_a", "Explained.", null).isEmpty());
        assertTrue(validate("queue", "stack", "is_a", "  ", null).isEmpty());
        assertTrue(validate("queue", "stack", "is_a", null, null).isEmpty());
        assertTrue(validator.validate(null, concepts, chunk, pages).isEmpty());
    }

    @Test
    void unknownTypeBecomesRelatedTo() {
        assertEquals(RelationshipType.RELATED_TO, validate("queue", "stack", "similar_to", "Explained.", null).orElseThrow().type());
        assertEquals(RelationshipType.RELATED_TO, validate("queue", "stack", null, "Explained.", null).orElseThrow().type());
    }

    @Test
    void relatedToHasTheSameIdInBothDirections() {
        Relationship one = validate("stack", "queue", "related_to", "Explained.", null).orElseThrow();
        Relationship other = validate("queue", "stack", "related_to", "Explained.", null).orElseThrow();

        assertEquals("queue--related_to--stack", one.id());
        assertEquals(one.id(), other.id());
    }

    @Test
    void directedTypesKeepTheirDirection() {
        assertEquals("stack--depends_on--queue", validate("stack", "queue", "depends_on", "E.", null).orElseThrow().id());
        assertEquals("queue--depends_on--stack", validate("queue", "stack", "depends_on", "E.", null).orElseThrow().id());
    }

    @Test
    void evidenceNotInTheTextIsRemovedAndTheChunkPagesAreKept() {
        Relationship r = validate("queue", "stack", "related_to", "Explained.", "queues and stacks are friends").orElseThrow();

        assertNull(r.evidence());
        assertEquals(2, r.startPage());
        assertEquals(3, r.endPage());
    }

    @Test
    void evidenceOnALaterPageGivesThatPage() {
        Relationship r = validate("queue", "stack", "related_to", "Explained.", "“A queue is the opposite”").orElseThrow();

        assertEquals("A queue is the opposite", r.evidence());
        assertEquals(3, r.startPage());
        assertEquals(3, r.endPage());
    }
}
