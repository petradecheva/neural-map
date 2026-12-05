package com.neuralmap.backend.document;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Path;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import com.neuralmap.backend.ai.AiClient;
import com.neuralmap.backend.processing.GraphStore;
import com.neuralmap.backend.processing.ProcessingState;
import com.neuralmap.backend.processing.ProcessingStatus;
import com.neuralmap.backend.processing.ProcessingTracker;
import com.neuralmap.backend.support.PdfTestUtil;

// Starts the whole app and sends fake HTTP requests to it (no real server port needed).
@SpringBootTest
@AutoConfigureMockMvc
class DocumentControllerTest {

    // static, because Spring reads the property before the test object is created
    @TempDir
    static Path uploadDir;

    // Point the app at the temp folder so tests never touch the real "uploads" folder.
    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("app.upload-dir", () -> uploadDir.toString());
    }

    // Uploads now start AI processing in the background. This fake replaces the real Ollama client
    // in this test (@Primary wins over OllamaClient), so tests never call the real model.
    @TestConfiguration
    static class FakeAiConfig {
        @Bean
        @Primary
        AiClient fakeAiClient() {
            return (prompt, schema) -> prompt.startsWith("You answer a student's question")
                    ? """
                      {"supported": true, "answer": "Enzymes make reactions faster.", "pages": [1]}
                      """
                    : """
                      {"concepts": [{"name": "Enzymes", "definition": "Proteins that speed up reactions.",
                                     "category": "definition", "evidence": "Enzymes speed up reactions."}]}
                      """;
        }
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    ProcessingTracker tracker;

    @Autowired
    GraphStore graphStore;

    private MockMultipartFile file(byte[] content) {
        return new MockMultipartFile("file", "lecture.pdf", "application/pdf", content);
    }

    @Test
    void uploadReturns201WithDocumentInfo() throws Exception {
        mvc.perform(multipart("/api/documents").file(file(PdfTestUtil.pdfBytes("Page one has enough text.", "Page two also has enough text."))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.fileName").value("lecture.pdf"))
                .andExpect(jsonPath("$.pageCount").value(2));
    }

    @Test
    void uploadOfNonPdfReturns400() throws Exception {
        mvc.perform(multipart("/api/documents").file(file("not a pdf".getBytes())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The file is not a valid PDF."));
    }

    @Test
    void uploadOfEmptyFileReturns400() throws Exception {
        mvc.perform(multipart("/api/documents").file(file(new byte[0])))
                .andExpect(status().isBadRequest());
    }

    @Test
    void uploadWithoutFileReturns400() throws Exception {
        mvc.perform(multipart("/api/documents"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void pagesReturnsExtractedTextOfUploadedDocument() throws Exception {
        String response = mvc.perform(multipart("/api/documents").file(file(PdfTestUtil.pdfBytes("Enzymes speed up reactions.", null))))
                .andReturn().getResponse().getContentAsString();
        String id = com.jayway.jsonpath.JsonPath.read(response, "$.id");

        mvc.perform(get("/api/documents/{id}/pages", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].pageNumber").value(1))
                .andExpect(jsonPath("$[0].lowText").value(false))
                .andExpect(jsonPath("$[1].lowText").value(true));
    }

    @Test
    void pagesOfUnknownIdReturns404() throws Exception {
        mvc.perform(get("/api/documents/{id}/pages", UUID.randomUUID()))
                .andExpect(status().isNotFound());
    }

    @Test
    void uploadStartsBackgroundProcessingThatEndsDone() throws Exception {
        String response = mvc.perform(multipart("/api/documents").file(file(PdfTestUtil.pdfBytes("Enzymes speed up reactions."))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        UUID id = UUID.fromString(com.jayway.jsonpath.JsonPath.read(response, "$.id"));

        // The work runs on another thread: wait up to 5 seconds for it to finish.
        long deadline = System.currentTimeMillis() + 5000;
        while (tracker.find(id).map(s -> s.status() != ProcessingStatus.DONE && s.status() != ProcessingStatus.FAILED).orElse(true)
                && System.currentTimeMillis() < deadline) {
            Thread.sleep(20);
        }

        // 1 chunk, counted twice: once for concepts, once for relationships
        assertEquals(new ProcessingState(ProcessingStatus.DONE, 2, 2, null), tracker.find(id).orElseThrow());
        assertEquals("enzymes", graphStore.find(id).orElseThrow().concepts().get(0).id());
    }

    // ---- status and concepts endpoints (step 4c)

    @Autowired
    DocumentStore documentStore;

    private UUID uploadAndWait() throws Exception {
        String response = mvc.perform(multipart("/api/documents").file(file(PdfTestUtil.pdfBytes("Enzymes speed up reactions."))))
                .andReturn().getResponse().getContentAsString();
        UUID id = UUID.fromString(com.jayway.jsonpath.JsonPath.read(response, "$.id"));
        long deadline = System.currentTimeMillis() + 5000;
        while (tracker.find(id).map(s -> s.status() != ProcessingStatus.DONE).orElse(true)
                && System.currentTimeMillis() < deadline) {
            Thread.sleep(20);
        }
        return id;
    }

    @Test
    void statusEndpointShowsDoneAfterProcessing() throws Exception {
        UUID id = uploadAndWait();

        mvc.perform(get("/api/documents/{id}/status", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DONE"))
                .andExpect(jsonPath("$.chunksDone").value(2))
                .andExpect(jsonPath("$.chunksTotal").value(2));
    }

    @Test
    void graphEndpointReturnsConceptsAndRelationships() throws Exception {
        UUID id = uploadAndWait();

        // only one concept, so there is nothing to connect: relationships is an empty list, not missing
        mvc.perform(get("/api/documents/{id}/graph", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.concepts.length()").value(1))
                .andExpect(jsonPath("$.concepts[0].id").value("enzymes"))
                .andExpect(jsonPath("$.relationships").isArray())
                .andExpect(jsonPath("$.relationships.length()").value(0));
    }

    @Test
    void conceptsEndpointReturnsTheConcepts() throws Exception {
        UUID id = uploadAndWait();

        mvc.perform(get("/api/documents/{id}/concepts", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value("enzymes"))
                .andExpect(jsonPath("$[0].category").value("DEFINITION"))
                .andExpect(jsonPath("$[0].evidence").value("Enzymes speed up reactions."))
                .andExpect(jsonPath("$[0].startPage").value(1));
    }

    @Test
    void conceptsWhileProcessingReturn409WithProgress() throws Exception {
        UUID id = UUID.randomUUID();
        documentStore.save(new Document(id, "slow.pdf", 1, java.util.List.of(new PageText(1, "text", false))));
        tracker.start(id, 4);
        tracker.progress(id, 1);

        mvc.perform(get("/api/documents/{id}/concepts", id))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The document is still being processed (1 of 4 parts done)."));
    }

    @Test
    void statusOfDocumentWithoutProcessingIsNotStarted() throws Exception {
        UUID id = UUID.randomUUID();
        documentStore.save(new Document(id, "old.pdf", 1, java.util.List.of(new PageText(1, "text", false))));

        mvc.perform(get("/api/documents/{id}/status", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("NOT_STARTED"));
    }

    @Test
    void statusAndConceptsOfUnknownIdReturn404() throws Exception {
        mvc.perform(get("/api/documents/{id}/status", UUID.randomUUID())).andExpect(status().isNotFound());
        mvc.perform(get("/api/documents/{id}/concepts", UUID.randomUUID())).andExpect(status().isNotFound());
    }

    @Test
    void processedUploadLeavesMetadataAndConceptFilesOnDisk() throws Exception {
        UUID id = uploadAndWait();

        org.junit.jupiter.api.Assertions.assertTrue(uploadDir.resolve(id + ".meta.json").toFile().exists());
        org.junit.jupiter.api.Assertions.assertTrue(uploadDir.resolve(id + ".concepts.json").toFile().exists());
    }

    // ---- document list and delete (step 7)

    @Test
    void listContainsAnUploadedDocumentWithItsStatus() throws Exception {
        UUID id = uploadAndWait();

        mvc.perform(get("/api/documents"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '%s')].fileName".formatted(id)).value("lecture.pdf"))
                .andExpect(jsonPath("$[?(@.id == '%s')].status".formatted(id)).value("DONE"));
    }

    @Test
    void deleteReturns204AndTheDocumentIsGone() throws Exception {
        UUID id = uploadAndWait();

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/documents/{id}", id))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/documents/{id}/status", id)).andExpect(status().isNotFound());
        org.junit.jupiter.api.Assertions.assertFalse(uploadDir.resolve(id + ".pdf").toFile().exists());
        org.junit.jupiter.api.Assertions.assertFalse(uploadDir.resolve(id + ".concepts.json").toFile().exists());
    }

    @Test
    void deleteOfUnknownDocumentReturns404() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/documents/{id}", UUID.randomUUID()))
                .andExpect(status().isNotFound());
    }

    @Test
    void deleteWhileProcessingReturns409() throws Exception {
        UUID id = UUID.randomUUID();
        documentStore.save(new Document(id, "slow.pdf", 1, java.util.List.of(new PageText(1, "text", false))));
        tracker.start(id, 4);

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/documents/{id}", id))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("This document is being processed. Please wait until it is finished."));
    }

    // ---- duplicates and process again

    @Test
    void sameFileUploadedTwiceReturns200WithTheSameId() throws Exception {
        byte[] pdf = PdfTestUtil.pdfBytes("A lecture about duplicate detection.");

        String first = mvc.perform(multipart("/api/documents").file(file(pdf)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.duplicate").value(false))
                .andReturn().getResponse().getContentAsString();
        String id = com.jayway.jsonpath.JsonPath.read(first, "$.id");

        mvc.perform(multipart("/api/documents").file(file(pdf)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.duplicate").value(true))
                .andExpect(jsonPath("$.id").value(id));
    }

    @Test
    void processAgainReturns202() throws Exception {
        UUID id = uploadAndWait();

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/documents/{id}/process", id))
                .andExpect(status().isAccepted());
    }

    @Test
    void processAgainWhileProcessingReturns409() throws Exception {
        UUID id = UUID.randomUUID();
        documentStore.save(new Document(id, "slow.pdf", 1, java.util.List.of(new PageText(1, "text", false))));
        tracker.start(id, 4);

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/documents/{id}/process", id))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("This document is already being processed."));
    }

    @Test
    void processAgainOfUnknownDocumentReturns404() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/documents/{id}/process", UUID.randomUUID()))
                .andExpect(status().isNotFound());
    }

    // ---- AI chat (step 8)

    private org.springframework.test.web.servlet.ResultActions ask(Object id, String json) throws Exception {
        return mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/documents/{id}/chat", id)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(json));
    }

    @Test
    void chatReturnsTheAnswerWithPages() throws Exception {
        UUID id = uploadAndWait();

        ask(id, "{\"question\": \"What do enzymes do?\", \"conceptId\": \"enzymes\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value("Enzymes make reactions faster."))
                .andExpect(jsonPath("$.supported").value(true))
                .andExpect(jsonPath("$.pages[0]").value(1));
    }

    @Test
    void chatWithEmptyQuestionReturns400() throws Exception {
        UUID id = uploadAndWait();

        ask(id, "{\"question\": \" \"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Please type a question."));
    }

    @Test
    void chatWithBrokenJsonReturns400() throws Exception {
        UUID id = uploadAndWait();

        ask(id, "{ not json").andExpect(status().isBadRequest());
    }

    @Test
    void chatAboutUnknownConceptReturns404() throws Exception {
        UUID id = uploadAndWait();

        ask(id, "{\"question\": \"Why?\", \"conceptId\": \"nope\"}").andExpect(status().isNotFound());
    }

    @Test
    void chatWhileProcessingReturns409() throws Exception {
        UUID id = UUID.randomUUID();
        documentStore.save(new Document(id, "slow.pdf", 1, java.util.List.of(new PageText(1, "text", false))));
        tracker.start(id, 4);

        ask(id, "{\"question\": \"Why?\"}").andExpect(status().isConflict());
    }
}
