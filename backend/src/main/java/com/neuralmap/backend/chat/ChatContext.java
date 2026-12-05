package com.neuralmap.backend.chat;

import java.util.List;

import com.neuralmap.backend.document.PageText;
import com.neuralmap.backend.extraction.Concept;

/**
 * What the model gets to see for one question.
 *
 * @param concept       the selected concept, or null
 * @param relationships the selected concept's relationships as readable sentences, e.g. "Stack is a Data Structure: ..."
 * @param passages      the chosen PDF pages (possibly shortened), in page order
 */
public record ChatContext(Concept concept, List<String> relationships, List<PageText> passages) {
}
