package com.neuralmap.backend.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.neuralmap.backend.document.PageText;
import com.neuralmap.backend.extraction.Concept;
import com.neuralmap.backend.extraction.ConceptCategory;
import com.neuralmap.backend.extraction.KnowledgeGraph;
import com.neuralmap.backend.extraction.Relationship;
import com.neuralmap.backend.extraction.RelationshipType;

class ChatContextBuilderTest {

    private final ChatContextBuilder builder = new ChatContextBuilder();

    private final List<PageText> pages = List.of(
            new PageText(1, "Introduction to the course and the exam rules.", false),
            new PageText(2, "A stack is a data structure. Push adds an element, pop removes the newest element.", false),
            new PageText(3, "", true),
            new PageText(4, "A queue works first in, first out. Queues are used in printers.", false),
            new PageText(5, "Hash tables map keys to values. Hashing is fast.", false));

    private final Concept stack = new Concept("stack", "Stack", "LIFO list.", ConceptCategory.DATA_STRUCTURE,
            "A stack is a data structure", 2, 2);
    private final Concept queue = new Concept("queue", "Queue", "FIFO list.", ConceptCategory.DATA_STRUCTURE, null, 4, 4);
    private final KnowledgeGraph graph = new KnowledgeGraph(List.of(stack, queue), List.of(
            new Relationship("queue--related_to--stack", "queue", "stack", RelationshipType.RELATED_TO,
                    "Both store elements in order.", null, 2, 4)));

    private List<Integer> pageNumbers(ChatContext context) {
        return context.passages().stream().map(PageText::pageNumber).toList();
    }

    @Test
    void conceptPageIsAlwaysIncluded() {
        ChatContext context = builder.build("Give me an example", stack, graph, pages);

        assertTrue(pageNumbers(context).contains(2));
    }

    @Test
    void pagesMatchingTheQuestionAreChosen() {
        ChatContext context = builder.build("Where are queues used?", null, graph, pages);

        assertEquals(List.of(4), pageNumbers(context));
    }

    @Test
    void atMostThreePagesInPageOrderAndLowTextPagesSkipped() {
        ChatContext context = builder.build("stack queue hash introduction", null, graph, pages);

        // "queue" and "hash" appear twice (also in "queues", "hashing") -> pages 4 and 5 rank highest;
        // pages 1 and 2 tie with one match each -> the earlier page wins; page 3 has no text
        assertEquals(List.of(1, 4, 5), pageNumbers(context));
    }

    @Test
    void noMatchGivesTheFirstReadablePage() {
        ChatContext context = builder.build("photosynthesis", null, graph, pages);

        assertEquals(List.of(1), pageNumbers(context));
    }

    @Test
    void relationshipsOfTheConceptBecomeSentences() {
        ChatContext context = builder.build("How is it related?", stack, graph, pages);

        assertEquals(List.of("Queue related to Stack: Both store elements in order."), context.relationships());
    }

    @Test
    void longPagesAreShortenedToStayUnderTheLimit() {
        List<PageText> longPages = List.of(
                new PageText(1, "stack ".repeat(3000), false),
                new PageText(2, "stack ".repeat(3000), false));

        ChatContext context = builder.build("stack", null, graph, longPages);

        int total = context.passages().stream().mapToInt(page -> page.text().length()).sum();
        assertTrue(total <= ChatContextBuilder.MAX_CHARS, "total was " + total);
    }

    @Test
    void stopWordsAndShortWordsAreNotKeywords() {
        assertEquals(java.util.Set.of("queues", "used"), ChatContextBuilder.keywords("Where are the queues used? Explain this"));
    }
}
