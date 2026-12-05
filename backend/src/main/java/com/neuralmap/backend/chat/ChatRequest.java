package com.neuralmap.backend.chat;

/**
 * A question from the student.
 *
 * @param question  the question text (required, at most 500 characters)
 * @param conceptId the concept the question is about, or null for a question about the whole document
 */
public record ChatRequest(String question, String conceptId) {
}
