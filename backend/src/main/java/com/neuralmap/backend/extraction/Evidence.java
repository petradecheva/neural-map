package com.neuralmap.backend.extraction;

import java.util.List;

import com.neuralmap.backend.document.PageText;

/** Checks that a quote from the model really appears in the PDF. Shared by the concept and relationship validators. */
final class Evidence {

    private Evidence() {
    }

    /** Removes spaces and quote marks around the quote. Null stays null. */
    static String clean(String quote) {
        return quote == null ? null : quote.strip().replaceAll("^[\"'“”„]+|[\"'“”„]+$", "");
    }

    /**
     * The page (inside the chunk) where the quote appears, or -1 if it is not found.
     * Shortened quotes ("...") and quotes under 3 words are not accepted: they would match too easily.
     */
    static int findPage(String quote, TextChunk chunk, List<PageText> pages) {
        if (quote == null || quote.isBlank()) return -1;
        if (quote.contains("...") || quote.contains("…")) return -1;
        if (quote.strip().split("\\s+").length < 3) return -1;
        String wanted = normalize(quote);
        for (PageText page : pages) {
            if (page.pageNumber() >= chunk.startPage() && page.pageNumber() <= chunk.endPage()
                    && normalize(page.text()).contains(wanted)) {
                return page.pageNumber();
            }
        }
        return -1;
    }

    /** Lower case and single spaces, so line breaks and capitals in the PDF don't matter. */
    static String normalize(String text) {
        return text.toLowerCase().replaceAll("\\s+", " ").strip();
    }
}
