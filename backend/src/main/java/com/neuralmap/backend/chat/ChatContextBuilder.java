package com.neuralmap.backend.chat;

import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.neuralmap.backend.document.PageText;
import com.neuralmap.backend.extraction.Concept;
import com.neuralmap.backend.extraction.KnowledgeGraph;
import com.neuralmap.backend.extraction.Relationship;

/**
 * Chooses the PDF passages for a question ("retrieval"), without an extra AI model:
 * the selected concept's own page comes first, then the pages that contain the most words of the question.
 * The total text is limited, so the prompt fits the model's context window.
 */
@Component
public class ChatContextBuilder {

    static final int MAX_PAGES = 3;
    static final int MAX_CHARS = 6000; // all passages together; leaves room for the question and the answer

    /** Small, common words that say nothing about the topic. */
    private static final Set<String> STOP_WORDS = Set.of(
            "what", "which", "when", "where", "does", "this", "that", "with", "from", "have", "about", "explain",
            "simpler", "terms", "give", "example", "should", "understand", "before", "learning", "between",
            "these", "those", "there", "their", "they", "would", "could", "important", "concept", "concepts",
            "relate", "relationship", "please", "more", "into", "your", "them", "then", "than", "very");

    public ChatContext build(String question, Concept concept, KnowledgeGraph graph, List<PageText> pages) {
        List<String> relationships = concept == null ? List.of() : sentences(concept, graph);

        Set<Integer> chosen = new LinkedHashSet<>();
        if (concept != null) {
            chosen.add(concept.startPage()); // where the concept (or its quote) is
        }
        Set<String> words = keywords(question + (concept == null ? "" : " " + concept.name()));
        pages.stream()
                .filter(page -> !page.lowText())
                .filter(page -> score(page, words) > 0)
                .sorted(Comparator.comparingInt((PageText page) -> score(page, words)).reversed()
                        .thenComparingInt(PageText::pageNumber))
                .map(PageText::pageNumber)
                .forEach(number -> {
                    if (chosen.size() < MAX_PAGES) chosen.add(number);
                });
        if (chosen.isEmpty()) {
            // nothing matched: give the start of the document, so the model can at least say it doesn't know
            pages.stream().filter(page -> !page.lowText()).limit(1).forEach(page -> chosen.add(page.pageNumber()));
        }

        return new ChatContext(concept, relationships, cut(pages, chosen));
    }

    /** Lower-case words of at least 4 letters that are not stop words. */
    static Set<String> keywords(String text) {
        return java.util.Arrays.stream(text.toLowerCase().split("[^\\p{L}\\p{N}]+"))
                .filter(word -> word.length() >= 4 && !STOP_WORDS.contains(word))
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /** How many times the keywords appear on the page. */
    static int score(PageText page, Set<String> words) {
        String text = page.text().toLowerCase();
        int score = 0;
        for (String word : words) {
            int from = 0;
            while ((from = text.indexOf(word, from)) != -1) {
                score++;
                from += word.length();
            }
        }
        return score;
    }

    /** The chosen pages in page order; each one shortened so that together they stay under MAX_CHARS. */
    private List<PageText> cut(List<PageText> pages, Set<Integer> chosen) {
        int perPage = MAX_CHARS / Math.max(1, chosen.size());
        return pages.stream()
                .filter(page -> chosen.contains(page.pageNumber()))
                .map(page -> page.text().length() <= perPage ? page
                        : new PageText(page.pageNumber(), page.text().substring(0, perPage), page.lowText()))
                .toList();
    }

    /** "Stack is a Data Structure: <explanation>" for every relationship of the concept. */
    private List<String> sentences(Concept concept, KnowledgeGraph graph) {
        Map<String, Concept> byId = graph.concepts().stream()
                .collect(Collectors.toMap(Concept::id, Function.identity(), (first, second) -> first));
        return graph.relationships().stream()
                .filter(r -> r.source().equals(concept.id()) || r.target().equals(concept.id()))
                .map(r -> sentence(r, byId))
                .toList();
    }

    private String sentence(Relationship r, Map<String, Concept> byId) {
        String source = byId.containsKey(r.source()) ? byId.get(r.source()).name() : r.source();
        String target = byId.containsKey(r.target()) ? byId.get(r.target()).name() : r.target();
        String type = r.type().jsonValue().replace('_', ' ');
        return source + " " + type + " " + target + ": " + r.explanation();
    }
}
