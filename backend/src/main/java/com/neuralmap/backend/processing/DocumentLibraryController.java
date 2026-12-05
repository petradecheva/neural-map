package com.neuralmap.backend.processing;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** List and delete documents. Shares the /api/documents path with DocumentController (different methods). */
@RestController
@RequestMapping("/api/documents")
public class DocumentLibraryController {

    private final DocumentLibraryService library;

    public DocumentLibraryController(DocumentLibraryService library) {
        this.library = library;
    }

    @GetMapping
    public List<DocumentSummary> list() {
        return library.list();
    }

    /** 202 Accepted: the work was started in the background; poll /status to follow it. */
    @PostMapping("/{id}/process")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ProcessingState reprocess(@PathVariable UUID id) {
        return library.reprocess(id);
    }

    /** 204 No Content: deleted, nothing to send back. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        library.delete(id);
    }
}
