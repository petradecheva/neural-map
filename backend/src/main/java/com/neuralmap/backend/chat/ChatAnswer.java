package com.neuralmap.backend.chat;

import java.util.List;

/**
 * The answer shown to the student.
 *
 * @param answer    written by the AI (an explanation, never presented as a quote)
 * @param supported true if the model says the passages answer the question AND it named at least one page we sent;
 *                  false means "the document doesn't cover this" and the frontend shows a warning
 * @param pages     the PDF pages the answer is based on; only pages that were really sent to the model
 */
public record ChatAnswer(String answer, boolean supported, List<Integer> pages) {
}
