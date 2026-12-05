# NeuralMap Dev Plan

Last updated: 2026-12-04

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
   - 5a setup (Vite, React, TypeScript, Tailwind, React Flow) - done
   - 5b upload screen with processing progress - done
   - 5c graph view: load concepts when DONE, nodes coloured by category, simple grid layout - done (light mode forced: React Flow 13 follows the system dark mode)
   - 5d **Graph polish**: custom node design (rounded card, category badge, shadow, hover effect), nodes fade in when the graph appears, `<MiniMap />` - done
6. **Relationships**: second AI pass, validate types and concept references, show as edges.
   - Backend: `RelationshipPrompt` (concept ids as a JSON-schema enum, max 8 per chunk, the 8 PRD types), `RelationshipValidator` (both ends must exist and differ, unknown type -> RELATED_TO, quote must appear in the PDF or evidence is null), `RelationshipExtractionService` (per chunk, only concepts on its pages or named in its text, skips chunks with fewer than 2). Saved with the concepts as one `KnowledgeGraph` by `GraphStore` (same `<id>.concepts.json` file, old files load with no relationships). `GET /api/documents/{id}/graph`. Progress counts every chunk twice (concepts pass + relationships pass).
   - Frontend: `@dagrejs/dagre` layout (general concept above, arrows point up; concepts without relationships in a grid below), labelled lines, arrow except for "related to", dashed = no verified quote, the selected concept's lines are highlighted and animated.
   - Real run (TextHeavy.pdf): 10 concepts, 11 relationships in 6 min (was ~4 min with concepts only); about 8 of 11 look right, 8 of 11 have a verified quote. The prompt asks for "source type target" in sentence order with an example per type, and contradicting opposite-direction duplicates are dropped; before that the model often reversed the direction.
7. **Details and documents**: concept details panel with sources, `GET /api/documents` list, `DELETE /api/documents/{id}`.
   - 7a details panel: click a concept (category, AI summary, quote + page or "no quote found", clickable connections) or a line (sentence, AI explanation, quote + page or "only inferred"). AI text and PDF quotes are labelled differently. Clicking a concept name in the panel zooms to it.
   - 7b `GET /api/documents` (name, pages, status; sorted by name) and `DELETE /api/documents/{id}` (204; deletes PDF, meta and graph; 409 while QUEUED/PROCESSING). Frontend: sidebar with upload + document list, open any document, delete with a confirm dialog. Each opened document is a `DocumentView` with `key={id}`, so no state leaks between documents.
7c. **Reuse saved graphs**:
   - Duplicate uploads: SHA-256 fingerprint of the PDF (in `<id>.meta.json`, computed at startup for older files). The same file again returns the existing document (200, `duplicate: true`) instead of saving a copy and running the AI again.
   - `POST /api/documents/{id}/process` (202; 409 while busy) runs the AI again on a saved PDF; the old graph stays until the new one is saved. "Process again" button, highlighted for failed, unprocessed or relationship-less documents.
   - The browser remembers the open document (`localStorage`), so a page reload shows it again.
8. **AI chat (FR-09)**: answers grounded in the PDF; start with simple context (concept, evidence, page chunks).
   - Done: `POST /api/documents/{id}/chat` with `{question, conceptId?}` -> `{answer, supported, pages}`. `ChatContextBuilder` picks up to 3 pages (the concept's page first, then pages with the most question words; max 6000 chars), plus the concept and its relationships. The model must use only these passages; page numbers that were not sent are dropped, and "supported" needs at least one real page. 400 empty/too long question, 404 unknown concept, 409 not processed yet, 503 AI problem.
   - Frontend: chat panel under the graph, questions about the selected concept or the whole document, suggestion buttons, "AI answer" label, pages or a "not found in the document" warning.
   - Real run (TextHeavy.pdf): a covered question was answered correctly with pages 1-2 in 105 s; "What is photosynthesis?" was correctly marked as not covered (36 s). No chat history yet: each question is answered on its own.

9. **Stretch: combined graphs** (PRD future scope, US-12 / Phase 4; only after the MVP works):
   - 9a merge concepts with the same id across chosen documents into one node with several sources (no AI). Data change: a concept gets a list of sources. `GET /api/graph?documents=a,b`, checkboxes + "Combine" in the document list, a marker for the source file on each card.
   - 9b (after the hackathon) cross-document relationships: pick likely related concept pairs (shared words or embeddings), ask the model per pair, validate as now. Always shown as AI-inferred (no single quote can show a cross-file link), with each concept's own quote.
   - 9c (after the hackathon) merge near-duplicates with different names using an Ollama embedding model (e.g. `nomic-embed-text`).

## Decisions
- Plain Spring `RestClient` for Ollama instead of Spring AI or LangChain4j. Revisit for the AI chat if needed.
- PostgreSQL later (P1); JSON files on disk until then.
- Graph stays 2D with React Flow. A 3D view (e.g. `react-force-graph-3d`) is only an optional extra after the MVP: harder to read and click, and a new large dependency.
- A cloud model is only an opt-in fallback if the local model is too slow, and needs a product decision first.

## Known small issues
- Chat answers take 30 s to 2 min on the CPU; retrieval is keyword-based (no embeddings), so questions using other words than the PDF may get weaker passages.
- Relationships are only found between concepts of the same chunk (no cross-chunk relationships).
- Documents processed before step 6 have no relationships: use "Process again".
- Processing takes about 1.5x as long since step 6 (two AI passes).
- The model still sometimes reverses a direction, mostly with USED_BY ("A used by B" when the text says A uses B).
- Near-duplicates with different names are not merged (e.g. "Reference Dependence" and "Reference Point Dependence").
- Categories fit computer science better than other subjects (e.g. a balance sheet becomes DATA_STRUCTURE, biases become EXAMPLE or THEORY).
