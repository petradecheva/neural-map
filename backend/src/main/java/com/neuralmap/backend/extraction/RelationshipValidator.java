package com.neuralmap.backend.extraction;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.neuralmap.backend.document.PageText;

/**
 * Checks one relationship from the model. The JSON being valid is not enough:
 * both ends must be existing (and different) concepts, the explanation must be there,
 * and the evidence quote must really appear in the PDF (otherwise it is removed).
 */
@Component
public class RelationshipValidator {

    public Optional<Relationship> validate(RawRelationship raw, List<Concept> concepts,
                                           TextChunk chunk, List<PageText> pages) {
        if (raw == null || isBlank(raw.source()) || isBlank(raw.target()) || isBlank(raw.explanation())) {
            return Optional.empty();
        }
        Map<String, Concept> byId = concepts.stream()
                .collect(Collectors.toMap(Concept::id, Function.identity(), (first, second) -> first));

        // The schema asks for ids, but a small model sometimes writes the name: both give the same id.
        String source = ConceptValidator.toId(raw.source().strip());
        String target = ConceptValidator.toId(raw.target().strip());
        if (!byId.containsKey(source) || !byId.containsKey(target) || source.equals(target)) {
            return Optional.empty();
        }

        RelationshipType type = parseType(raw.type());
        if (!type.directed() && source.compareTo(target) > 0) {
            // "B related to A" is stored as "A related to B", so both spellings give the same id
            String swap = source;
            source = target;
            target = swap;
        }
        String id = source + "--" + type.jsonValue() + "--" + target;

        String evidence = Evidence.clean(raw.evidence());
        int page = Evidence.findPage(evidence, chunk, pages);
        if (page == -1) {
            return Optional.of(new Relationship(id, source, target, type, raw.explanation().strip(),
                    null, chunk.startPage(), chunk.endPage()));
        }
        return Optional.of(new Relationship(id, source, target, type, raw.explanation().strip(),
                evidence, page, page));
    }

    /** Unknown types become RELATED_TO, the most general one. */
    private RelationshipType parseType(String text) {
        if (text == null) {
            return RelationshipType.RELATED_TO;
        }
        try {
            return RelationshipType.valueOf(text.strip().toUpperCase());
        } catch (IllegalArgumentException e) {
            return RelationshipType.RELATED_TO;
        }
    }

    private boolean isBlank(String text) {
        return text == null || text.isBlank();
    }
}
