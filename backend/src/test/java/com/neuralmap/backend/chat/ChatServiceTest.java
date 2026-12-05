package com.neuralmap.backend.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.neuralmap.backend.ai.AiException;
import com.neuralmap.backend.document.Document;
import com.neuralmap.backend.document.DocumentService;
import com.neuralmap.backend.document.DocumentStore;
import com.neuralmap.backend.document.FileStorageService;
import com.neuralmap.backend.document.MetadataStore;
import com.neuralmap.backend.document.PageText;
import com.neuralmap.backend.document.TextExtractionService;
import com.neuralmap.backend.exception.ConceptNotFoundException;
import com.neuralmap.backend.exception.ConceptsNotReadyException;
import com.neuralmap.backend.exception.InvalidRequestException;
import com.neuralmap.backend.extraction.Concept;
import com.neuralmap.backend.extraction.ConceptCategory;
import com.neuralmap.backend.extraction.KnowledgeGraph;
import com.neuralmap.backend.processing.GraphStore;
import com.neuralmap.backend.processing.ProcessingResultService;
import com.neuralmap.backend.processing.ProcessingTracker;

import tools.jackson.databind.json.JsonMapper;

class ChatServiceTest {

    @TempDir
    Path tempDir;

    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private final DocumentStore documentStore = new DocumentStore();
    private final ProcessingTracker tracker = new ProcessingTracker();
    private final UUID id = UUID.randomUUID();
    private final Concept stack = new Concept("stack", "Stack", "LIFO list.", ConceptCategory.DATA_STRUCTURE, null, 2, 2);

    private final List<String> prompts = new ArrayList<>();
    private String nextAnswer;
    private ChatService service;
    private GraphStore graphStore;

    @BeforeEach
    void setUp() {
        String dir = tempDir.toString();
        graphStore = new GraphStore(dir, jsonMapper);
        DocumentService documents = new DocumentService(new FileStorageService(dir), new TextExtractionService(dir),
                documentStore, new MetadataStore(dir, jsonMapper), event -> { });
        ProcessingResultService results = new ProcessingResultService(documents, tracker, graphStore);
        service = new ChatService(documents, results, new ChatContextBuilder(), new ChatPrompt(), (prompt, schema) -> {
            prompts.add(prompt);
            return nextAnswer;
        }, jsonMapper);

        documentStore.save(new Document(id, "notes.pdf", 10, List.of(
                new PageText(1, "Course introduction.", false),
                new PageText(2, "A stack is a data structure: push adds, pop removes the newest element.", false))));
        graphStore.save(id, new KnowledgeGraph(List.of(stack), List.of()));
    }

    @Test
    void answerWithRealPagesIsSupported() {
        nextAnswer = """
                {"supported": true, "answer": " A stack is like a pile of plates. ", "pages": [2, 2]}
                """;

        ChatAnswer answer = service.ask(id, new ChatRequest("Explain the stack simply", "stack"));

        assertEquals(new ChatAnswer("A stack is like a pile of plates.", true, List.of(2)), answer);
        assertTrue(prompts.get(0).contains("The question is about the concept \"Stack\""));
        assertTrue(prompts.get(0).contains("[Page 2]"));
        assertTrue(prompts.get(0).contains("Question: Explain the stack simply"));
    }

    @Test
    void pagesThatWereNotSentAreDropped() {
        // the model only got page 2 (and maybe 1); page 9 does not even exist
        nextAnswer = """
                {"supported": true, "answer": "Text.", "pages": [9, 2]}
                """;

        assertEquals(List.of(2), service.ask(id, new ChatRequest("stack", "stack")).pages());
    }

    @Test
    void supportedWithoutAnyRealPageIsNotSupported() {
        nextAnswer = """
                {"supported": true, "answer": "Text.", "pages": [42]}
                """;

        ChatAnswer answer = service.ask(id, new ChatRequest("stack", null));

        assertFalse(answer.supported());
        assertEquals(List.of(), answer.pages());
    }

    @Test
    void unsupportedAnswerIsPassedOnWithoutPages() {
        nextAnswer = """
                {"supported": false, "answer": "The document does not cover photosynthesis.", "pages": [2]}
                """;

        ChatAnswer answer = service.ask(id, new ChatRequest("What is photosynthesis?", null));

        assertFalse(answer.supported());
        assertEquals(List.of(), answer.pages());
        assertEquals("The document does not cover photosynthesis.", answer.answer());
    }

    @Test
    void emptyOrTooLongQuestionIsRejectedWithoutAskingTheModel() {
        assertThrows(InvalidRequestException.class, () -> service.ask(id, new ChatRequest("  ", null)));
        assertThrows(InvalidRequestException.class, () -> service.ask(id, new ChatRequest(null, null)));
        assertThrows(InvalidRequestException.class, () -> service.ask(id, new ChatRequest("x".repeat(501), null)));
        assertTrue(prompts.isEmpty());
    }

    @Test
    void unknownConceptIsNotFound() {
        assertThrows(ConceptNotFoundException.class, () -> service.ask(id, new ChatRequest("Why?", "heap")));
    }

    @Test
    void documentStillProcessingCannotBeAsked() {
        tracker.start(id, 4);

        assertThrows(ConceptsNotReadyException.class, () -> service.ask(id, new ChatRequest("Why?", null)));
    }

    @Test
    void brokenOrEmptyModelAnswerBecomesAnAiError() {
        nextAnswer = "{ not json";
        assertThrows(AiException.class, () -> service.ask(id, new ChatRequest("stack", null)));

        nextAnswer = """
                {"supported": true, "answer": "  ", "pages": [2]}
                """;
        assertThrows(AiException.class, () -> service.ask(id, new ChatRequest("stack", null)));
    }
}
