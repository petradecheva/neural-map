package com.neuralmap.backend.chat;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.neuralmap.backend.ai.AiClient;
import com.neuralmap.backend.ai.AiException;
import com.neuralmap.backend.document.Document;
import com.neuralmap.backend.document.DocumentService;
import com.neuralmap.backend.document.PageText;
import com.neuralmap.backend.exception.ConceptNotFoundException;
import com.neuralmap.backend.exception.InvalidRequestException;
import com.neuralmap.backend.extraction.Concept;
import com.neuralmap.backend.extraction.KnowledgeGraph;
import com.neuralmap.backend.processing.ProcessingResultService;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Answers a question about a document: choose passages -> prompt -> AI -> check the answer.
 * Page numbers in the answer are kept only if those pages were really sent to the model.
 */
@Service
public class ChatService {

    private static final Logger log = LoggerFactory.getLogger(ChatService.class);

    static final int MAX_QUESTION_LENGTH = 500;

    private final DocumentService documents;
    private final ProcessingResultService results;
    private final ChatContextBuilder contextBuilder;
    private final ChatPrompt prompt;
    private final AiClient aiClient;
    private final JsonMapper jsonMapper;

    public ChatService(DocumentService documents, ProcessingResultService results, ChatContextBuilder contextBuilder,
                       ChatPrompt prompt, AiClient aiClient, JsonMapper jsonMapper) {
        this.documents = documents;
        this.results = results;
        this.contextBuilder = contextBuilder;
        this.prompt = prompt;
        this.aiClient = aiClient;
        this.jsonMapper = jsonMapper;
    }

    public ChatAnswer ask(UUID documentId, ChatRequest request) {
        String question = request == null || request.question() == null ? "" : request.question().strip();
        if (question.isEmpty()) {
            throw new InvalidRequestException("Please type a question.");
        }
        if (question.length() > MAX_QUESTION_LENGTH) {
            throw new InvalidRequestException("The question is too long (at most %d characters).".formatted(MAX_QUESTION_LENGTH));
        }

        Document document = documents.get(documentId); // 404 for unknown documents
        KnowledgeGraph graph = results.graph(documentId); // 409 until processing is DONE
        Concept concept = findConcept(graph, request.conceptId());

        ChatContext context = contextBuilder.build(question, concept, graph, document.pages());
        String json = aiClient.generate(prompt.build(question, context), prompt.schema());
        return check(parse(json), context);
    }

    private Concept findConcept(KnowledgeGraph graph, String conceptId) {
        if (conceptId == null || conceptId.isBlank()) {
            return null;
        }
        return graph.concepts().stream()
                .filter(concept -> concept.id().equals(conceptId))
                .findFirst()
                .orElseThrow(() -> new ConceptNotFoundException("This concept does not exist in the document."));
    }

    private RawChatAnswer parse(String json) {
        try {
            RawChatAnswer raw = jsonMapper.readValue(json, RawChatAnswer.class);
            if (raw == null || raw.answer() == null || raw.answer().isBlank()) {
                throw new AiException("The AI gave an empty answer. Please try again.", null);
            }
            return raw;
        } catch (JacksonException e) {
            log.warn("The model returned invalid JSON for a chat answer: {}", e.getOriginalMessage());
            throw new AiException("The AI gave an unreadable answer. Please try again.", e);
        }
    }

    /** Keeps only real page numbers; "supported" needs the model's yes AND at least one real page. */
    static ChatAnswer check(RawChatAnswer raw, ChatContext context) {
        Set<Integer> sent = context.passages().stream().map(PageText::pageNumber).collect(Collectors.toSet());
        List<Integer> pages = raw.pages() == null ? List.of() : raw.pages().stream()
                .filter(page -> page != null && sent.contains(page))
                .distinct()
                .sorted()
                .toList();
        boolean supported = Boolean.TRUE.equals(raw.supported()) && !pages.isEmpty();
        return new ChatAnswer(raw.answer().strip(), supported, supported ? pages : List.of());
    }
}
