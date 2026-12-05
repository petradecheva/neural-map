package com.neuralmap.backend.processing;

import java.util.List;
import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.neuralmap.backend.extraction.Concept;
import com.neuralmap.backend.extraction.KnowledgeGraph;

/** Read the AI processing results of a document. */
@RestController
@RequestMapping("/api/documents/{id}")
public class ProcessingController {

    private final ProcessingResultService results;

    public ProcessingController(ProcessingResultService results) {
        this.results = results;
    }

    /** Status and progress, for the frontend to poll while it waits. */
    @GetMapping("/status")
    public ProcessingState status(@PathVariable UUID id) {
        return results.status(id);
    }

    /** The extracted concepts, once the status is DONE. */
    @GetMapping("/concepts")
    public List<Concept> concepts(@PathVariable UUID id) {
        return results.graph(id).concepts();
    }

    /** Concepts (nodes) and relationships (edges) together, once the status is DONE. */
    @GetMapping("/graph")
    public KnowledgeGraph graph(@PathVariable UUID id) {
        return results.graph(id);
    }
}
