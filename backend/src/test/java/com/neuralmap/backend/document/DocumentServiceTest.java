package com.neuralmap.backend.document;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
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
import org.springframework.mock.web.MockMultipartFile;

import com.neuralmap.backend.exception.DocumentNotFoundException;
import com.neuralmap.backend.exception.InvalidDocumentException;
import com.neuralmap.backend.support.PdfTestUtil;

import tools.jackson.databind.json.JsonMapper;

class DocumentServiceTest {

    @TempDir
    Path tempDir;

    DocumentService service;
    DocumentStore store;
    // A fake event publisher: it just collects the published events so tests can check them.
    List<Object> published = new ArrayList<>();

    // Runs before every test: builds the service by hand with the real classes (no Spring needed).
    @BeforeEach
    void setUp() {
        store = new DocumentStore();
        service = new DocumentService(
                new FileStorageService(tempDir.toString()),
                new TextExtractionService(tempDir.toString()),
                store,
                new MetadataStore(tempDir.toString(), JsonMapper.builder().build()),
                published::add);
    }

    private MockMultipartFile file(byte[] content) {
        return new MockMultipartFile("file", "notes.pdf", "application/pdf", content);
    }

    @Test
    void validateRejectsEmptyFile() {
        assertThrows(InvalidDocumentException.class, () -> service.validate(file(new byte[0])));
    }

    @Test
    void validateRejectsFileWithoutPdfHeader() {
        assertThrows(InvalidDocumentException.class, () -> service.validate(file("hello world".getBytes())));
    }

    @Test
    void validateAcceptsRealPdf() {
        assertDoesNotThrow(() -> service.validate(file(PdfTestUtil.pdfBytes("Some readable text here."))));
    }

    @Test
    void uploadSavesFileAndStoresDocument() {
        Document doc = service.upload(file(PdfTestUtil.pdfBytes("Some readable text here."))).document();

        assertEquals("notes.pdf", doc.fileName());
        assertEquals(1, doc.pages().size());
        assertTrue(tempDir.resolve(doc.id() + ".pdf").toFile().exists());
        assertEquals(doc, service.get(doc.id()));
    }

    @Test
    void uploadRemovesTheSavedFileWhenExtractionFails() {
        // valid PDF, but no text at all -> extraction throws
        byte[] blank = PdfTestUtil.pdfBytes((String) null);

        assertThrows(InvalidDocumentException.class, () -> service.upload(file(blank)));

        // the file saved before the failure must be cleaned up
        assertEquals(0, tempDir.toFile().list().length);
    }

    @Test
    void getThrowsForUnknownId() {
        assertThrows(DocumentNotFoundException.class, () -> service.get(UUID.randomUUID()));
    }

    @Test
    void loadIDsReloadsSavedPdfsAndSkipsOtherFiles() throws Exception {
        UUID id = UUID.randomUUID();
        PdfTestUtil.createPdf(tempDir.resolve(id + ".pdf"), "Saved earlier, readable text.");
        java.nio.file.Files.writeString(tempDir.resolve("notes.txt"), "not a pdf");

        service.loadIDs();

        assertTrue(store.find(id).isPresent());
        assertFalse(store.find(UUID.randomUUID()).isPresent());
    }

    @Test
    void uploadAnnouncesTheNewDocument() {
        Document doc = service.upload(file(PdfTestUtil.pdfBytes("Some readable text here."))).document();

        assertEquals(List.of(new DocumentUploadedEvent(doc)), published);
    }

    @Test
    void failedUploadAnnouncesNothing() {
        assertThrows(InvalidDocumentException.class, () -> service.upload(file(PdfTestUtil.pdfBytes((String) null))));
        assertThrows(InvalidDocumentException.class, () -> service.upload(file("not a pdf".getBytes())));

        assertTrue(published.isEmpty());
    }

    // ---- metadata (step 4d)

    private DocumentService serviceAfterRestart(DocumentStore newStore) {
        // a brand-new service and store on the same folder = what the app sees after a restart
        return new DocumentService(
                new FileStorageService(tempDir.toString()),
                new TextExtractionService(tempDir.toString()),
                newStore,
                new MetadataStore(tempDir.toString(), JsonMapper.builder().build()),
                event -> { });
    }

    @Test
    void uploadSavesTheMetadataFile() {
        Document doc = service.upload(file(PdfTestUtil.pdfBytes("Some readable text here."))).document();

        assertTrue(tempDir.resolve(doc.id() + ".meta.json").toFile().exists());
    }

    @Test
    void originalNameAndSizeSurviveARestart() {
        Document doc = service.upload(file(PdfTestUtil.pdfBytes("Some readable text here."))).document();

        DocumentStore newStore = new DocumentStore();
        serviceAfterRestart(newStore).loadIDs();

        Document reloaded = newStore.find(doc.id()).orElseThrow();
        assertEquals("notes.pdf", reloaded.fileName());
        assertEquals(doc.sizeBytes(), reloaded.sizeBytes());
    }

    @Test
    void missingFileNameFallsBackToDocumentPdf() {
        Document doc = service.upload(new MockMultipartFile("file", "", "application/pdf",
                PdfTestUtil.pdfBytes("Some readable text here."))).document();

        assertEquals("document.pdf", doc.fileName());
    }

    // ---- duplicate detection

    private long pdfFilesOnDisk() throws Exception {
        try (var files = java.nio.file.Files.list(tempDir)) {
            return files.filter(f -> f.toString().endsWith(".pdf")).count();
        }
    }

    @Test
    void sameFileUploadedTwiceGivesTheExistingDocument() throws Exception {
        byte[] pdf = PdfTestUtil.pdfBytes("Some readable text here.");

        UploadResult first = service.upload(file(pdf));
        UploadResult second = service.upload(file(pdf));

        assertFalse(first.duplicate());
        assertTrue(second.duplicate());
        assertEquals(first.document().id(), second.document().id());
        assertEquals(1, pdfFilesOnDisk());
        assertEquals(1, published.size()); // no second AI run
    }

    @Test
    void differentFileGivesANewDocument() {
        UploadResult first = service.upload(file(PdfTestUtil.pdfBytes("Some readable text here.")));
        UploadResult second = service.upload(file(PdfTestUtil.pdfBytes("A completely different lecture.")));

        assertFalse(second.duplicate());
        assertFalse(first.document().id().equals(second.document().id()));
    }

    @Test
    void duplicatesAreRecognisedAfterARestart() {
        byte[] pdf = PdfTestUtil.pdfBytes("Some readable text here.");
        UUID id = service.upload(file(pdf)).document().id();

        DocumentStore newStore = new DocumentStore();
        DocumentService restarted = serviceAfterRestart(newStore);
        restarted.loadIDs();

        UploadResult again = restarted.upload(file(pdf));
        assertTrue(again.duplicate());
        assertEquals(id, again.document().id());
    }

    @Test
    void olderUploadWithoutFingerprintGetsOneAtStartup() throws Exception {
        byte[] pdf = PdfTestUtil.pdfBytes("Some readable text here.");
        UUID id = service.upload(file(pdf)).document().id();
        // make the meta file look like one from before fingerprints existed
        java.nio.file.Files.writeString(tempDir.resolve(id + ".meta.json"), "{\"fileName\":\"old.pdf\",\"sizeBytes\":5}");

        DocumentStore newStore = new DocumentStore();
        DocumentService restarted = serviceAfterRestart(newStore);
        restarted.loadIDs();

        assertTrue(java.nio.file.Files.readString(tempDir.resolve(id + ".meta.json")).contains("contentHash"));
        assertEquals(id, restarted.upload(file(pdf)).document().id());
    }

    @Test
    void deletedFileCanBeUploadedAgainAsANewDocument() {
        byte[] pdf = PdfTestUtil.pdfBytes("Some readable text here.");
        UUID id = service.upload(file(pdf)).document().id();
        service.delete(id);

        UploadResult again = service.upload(file(pdf));

        assertFalse(again.duplicate());
        assertFalse(id.equals(again.document().id()));
    }
}
