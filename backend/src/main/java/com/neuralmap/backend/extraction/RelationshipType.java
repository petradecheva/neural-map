package com.neuralmap.backend.extraction;

/**
 * The allowed relationship types (PRD FR-04). New types can be added here;
 * the prompt and the JSON schema are built from this list.
 * The meaning is always read as "source TYPE target", e.g. "Stack IS_A Data structure".
 */
public enum RelationshipType {
    RELATED_TO("clearly connected in another way, no direction (e.g. supply related_to demand)", false),
    DEPENDS_ON("you must understand the target first (e.g. recursion depends_on function)", true),
    IS_A("the source is a kind of the target (e.g. stack is_a data structure)", true),
    PART_OF("the source is one part of the target (e.g. engine part_of car)", true),
    EXAMPLE_OF("the source is a concrete example of the target (e.g. bubble sort example_of sorting algorithm)", true),
    USED_BY("the source is used by the target (e.g. hammer used_by carpenter)", true),
    PRODUCES("the source creates or results in the target (e.g. photosynthesis produces oxygen)", true),
    IMPLEMENTS("the source is a concrete implementation of the target (e.g. array list implements list)", true);

    private final String meaning;
    private final boolean directed;

    RelationshipType(String meaning, boolean directed) {
        this.meaning = meaning;
        this.directed = directed;
    }

    /** The spelling used in the prompt and the JSON schema, e.g. "depends_on". */
    public String jsonValue() {
        return name().toLowerCase();
    }

    /** Explanation for the model. */
    public String meaning() {
        return meaning;
    }

    /** False for RELATED_TO: "A related to B" is the same as "B related to A". */
    public boolean directed() {
        return directed;
    }
}
