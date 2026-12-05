package com.neuralmap.backend.extraction;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;

import com.neuralmap.backend.document.PageText;
@Component
public class ConceptValidator { 
    
    public Optional<Concept> validate(RawConcept raw, TextChunk chunk, List<PageText> pages) {
        // check for null BEFORE calling methods on raw, otherwise a missing field crashes with NullPointerException
        if(raw == null || raw.name() == null || raw.definition() == null || raw.definition().isBlank()|| raw.name().isBlank()){
            return Optional.empty();
        }
        String rawName = raw.name().strip();
        String rawDefinition = raw.definition().strip();
        String id = toId(rawName);
        if(id.isEmpty()) {
            return Optional.empty();
        }
        String evidence = Evidence.clean(raw.evidence());
        int page = Evidence.findPage(evidence, chunk, pages);
        ConceptCategory category = parseCategory(raw.category());
        if( page!=-1) return Optional.of(new Concept(id, rawName, rawDefinition, category, evidence, page, page));
        else return Optional.of(new Concept(id, rawName, rawDefinition, category, null, chunk.startPage(), chunk.endPage()));

    }

    private ConceptCategory parseCategory(String text){
        if(text == null){
            return ConceptCategory.OTHER;
        }
        try {
            return ConceptCategory.valueOf(text.strip().toUpperCase());
        } catch(IllegalArgumentException ex){
            return ConceptCategory.OTHER;
        }
    }

    /** Also used by RelationshipValidator, to turn a concept name from the model into an id. */
    static String toId(String name){
        return name.toLowerCase().replaceAll("[^\\p{L}\\p{N}]+", "-").replaceAll("^-+|-+$", "");
    }
}
