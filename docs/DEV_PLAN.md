# NeuralMap Dev Plan

Last updated: 2026-11-25

## Done
- Spring Boot backend (Gradle, Java 17), health check
- PDF upload with validation (`POST /api/documents`), global error handling
- File storage under a UUID, reload of saved documents at startup
- Page-by-page text extraction with low-text detection (`GET /api/documents/{id}/pages`)
- In-memory document store, 404 for unknown ids
- Tests for extraction, document service and controller
- AI client: `AiClient` interface + `OllamaClient` (RestClient, JSON schema output), 503 when the model is unavailable

- Chunking: `ChunkingService` merges pages into chunks of up to 6000 chars (`TextChunk(startPage, endPage, text)`), skips low-text pages
- Ollama context window set to 8192 tokens (`app.ollama.context-size`)
- Speed test (`ConceptSpeedCheck`, manual): ~70-120 s per chunk on CPU. 35-page summary: 9 chunks, ~15 min for concepts. 41-slide deck: 5 chunks, ~9 min. Time depends mostly on the number of calls and the answer length.

- Concept extraction: `ConceptPrompt` (max 8 per chunk, category enum incl. METHOD and OTHER), `ConceptValidator` (required fields, evidence must appear in the text, page taken from the quote), `ConceptExtractionService` (skips chunks with broken JSON, merges duplicates by id). Model temperature 0.2.
- Full run (`ConceptExtractionCheck`, manual): 41-slide deck -> 31 concepts in 6.8 min, 81% verified quotes; 5-page text -> 10 concepts in 2.7 min, 90% verified quotes.
- Background processing: after upload, concept extraction runs on one background thread (status QUEUED, PROCESSING, DONE, FAILED, NOT_STARTED, with chunk progress). `GET /api/documents/{id}/status` and `GET /api/documents/{id}/concepts` (409 until DONE).
- Results saved next to the PDF: `<id>.meta.json` (file name, size) and `<id>.concepts.json`; restored after a restart. Documents interrupted by a restart stay NOT_STARTED (no automatic reprocessing).

## Next, in order
5. **Thin frontend slice**: React + Vite + React Flow; upload a PDF and show the concepts as nodes.
6. **Relationships**: second AI pass, validate types and concept references, show as edges.
7. **Details and documents**: concept details panel with sources, `GET /api/documents` list, `DELETE /api/documents/{id}`.
8. **AI chat (FR-09)**: answers grounded in the PDF; start with simple context (concept, evidence, page chunks).

## Decisions
- Plain Spring `RestClient` for Ollama instead of Spring AI or LangChain4j. Revisit for the AI chat if needed.
- PostgreSQL later (P1); JSON files on disk until then.
- A cloud model is only an opt-in fallback if the local model is too slow, and needs a product decision first.

## Known small issues
- Near-duplicates with different names are not merged (e.g. "Reference Dependence" and "Reference Point Dependence").
- Categories fit computer science better than other subjects (e.g. a balance sheet becomes DATA_STRUCTURE, biases become EXAMPLE or THEORY).
