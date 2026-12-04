package com.neuralmap.backend.extraction;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

import com.neuralmap.backend.ai.OllamaClient;
import com.neuralmap.backend.document.PageText;
import com.neuralmap.backend.document.TextExtractionService;

import tools.jackson.databind.json.JsonMapper;

/**
 * Manual check of the full concept pipeline on one whole PDF, with the real model.
 * Needs Ollama running. Skipped in normal test runs. Can take 10+ minutes.
 *
 * Run from the backend folder:
 *   RUN_AI_CHECK=true ./gradlew test --tests '*ConceptExtractionCheck' --rerun -i
 * Optional: AI_CHECK_PDF=path/to/file.pdf (default: uploads/lectures/Presentation.pdf)
 * Result lines start with "CHECK|".
 */
@EnabledIfEnvironmentVariable(named = "RUN_AI_CHECK", matches = "true")
class ConceptExtractionCheck {

    @TempDir
    Path tempDir;

    @Test
    void extractConceptsFromAWholePdf() throws Exception {
        Path pdf = Path.of(System.getenv().getOrDefault("AI_CHECK_PDF", "uploads/lectures/Presentation.pdf"));

        // Same settings as application.properties.
        OllamaClient ai = new OllamaClient("http://localhost:11434", "qwen3.5:4b", 600, 8192, 0.2);
        ConceptExtractionService service = new ConceptExtractionService(
                ai, new ConceptPrompt(), new ConceptValidator(), JsonMapper.builder().build());

        UUID id = UUID.randomUUID();
        Files.copy(pdf, tempDir.resolve(id + ".pdf"));
        List<PageText> pages = new TextExtractionService(tempDir.toString()).extract(id);
        List<TextChunk> chunks = new ChunkingService().chunk(pages);
        report("%s: %d pages, %d chunks", pdf.getFileName(), pages.size(), chunks.size());

        long start = System.currentTimeMillis();
        List<Concept> concepts = service.extract(chunks, pages);
        double minutes = (System.currentTimeMillis() - start) / 60000.0;

        for (Concept c : concepts) {
            String pagesText = c.startPage() == c.endPage() ? "p" + c.startPage() : "p" + c.startPage() + "-" + c.endPage();
            report("%-35s %-20s %-7s %s | %s", c.id(), c.category(), pagesText,
                    c.evidence() == null ? "NO QUOTE" : "quote   ", c.definition());
        }

        long withEvidence = concepts.stream().filter(c -> c.evidence() != null).count();
        Map<ConceptCategory, Integer> byCategory = new EnumMap<>(ConceptCategory.class);
        concepts.forEach(c -> byCategory.merge(c.category(), 1, Integer::sum));

        report("==== %d concepts in %.1f min (%.1f min per chunk)", concepts.size(), minutes, minutes / Math.max(1, chunks.size()));
        report("==== verified quotes: %d of %d (%.0f%%)", withEvidence, concepts.size(),
                concepts.isEmpty() ? 0.0 : 100.0 * withEvidence / concepts.size());
        report("==== categories: %s", byCategory);
    }

    private static void report(String format, Object... args) {
        System.out.println("CHECK| " + format.formatted(args));
    }
}
