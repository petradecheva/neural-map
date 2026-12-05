package com.neuralmap.backend.document;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/documents")
public class DocumentController {

    private final DocumentService docService;
   
    public DocumentController(DocumentService docService) {
        this.docService = docService;
        
    }

    /** 201 Created for a new document; 200 OK if the same file was already uploaded (nothing new was created). */
    @PostMapping
    public ResponseEntity<UploadResponse> upload(@RequestParam("file") MultipartFile file){
        UploadResult result = docService.upload(file);
        Document doc = result.document();
        UploadResponse body = new UploadResponse(doc.id(), doc.fileName(), doc.sizeBytes(), doc.pages().size(), result.duplicate());
        return ResponseEntity.status(result.duplicate() ? HttpStatus.OK : HttpStatus.CREATED).body(body);
    }

    @GetMapping("/{id}/pages")
    public List<PageText> pages(@PathVariable UUID id){
        return docService.get(id).pages();
    }

}
