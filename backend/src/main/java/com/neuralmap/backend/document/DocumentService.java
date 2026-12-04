package com.neuralmap.backend.document;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.neuralmap.backend.exception.DocumentNotFoundException;
import com.neuralmap.backend.exception.InvalidDocumentException;
@Service
public class DocumentService {
    private final FileStorageService fileService;
    private final TextExtractionService extractionService;
    private final DocumentStore docStore;
    private final ApplicationEventPublisher events;
    private static final Logger log = LoggerFactory.getLogger(DocumentService.class);
    public DocumentService(FileStorageService fileService, TextExtractionService extractionService, DocumentStore docStore,
                           ApplicationEventPublisher events){
        this.fileService = fileService;
        this.extractionService = extractionService;
        this.docStore = docStore;
        this.events = events;
    }

    public void validate(MultipartFile file)  {
        if (file.isEmpty()) {
                throw new InvalidDocumentException("The file is empty.");
        }
        // check the real PDF header: the first bytes are "%PDF-"
        try (InputStream content = file.getInputStream()) {
            byte[] head = content.readNBytes(5);
            String headString = new String(head, StandardCharsets.US_ASCII);
            if(!headString.equals("%PDF-")) {
                throw new InvalidDocumentException("The file is not a valid PDF.");
            }
        } catch (IOException e){
            throw new InvalidDocumentException("There is a problem reading the file.");
        }
        
    }

    public Document upload(MultipartFile file){
        validate(file);
        List<PageText> list;
        Document doc;
        UUID id = fileService.save(file);
        try{
            list = extractionService.extract(id);
            doc = new Document(id, file.getOriginalFilename(), file.getSize(), list);
            docStore.save(doc);
        } catch(RuntimeException e){
            fileService.delete(id);
            throw e;
        }
        // Tell the rest of the app (the AI processing) that a new document is ready.
        // Outside the try: a problem there must not delete the already saved upload.
        events.publishEvent(new DocumentUploadedEvent(doc));
        return doc;
        
    }

    public Document get(UUID id){
        Document doc = docStore.find(id).orElseThrow(()-> new DocumentNotFoundException("The Document cannot be found in the storage"));
        return doc;
    }
    
    @EventListener(ApplicationReadyEvent.class)
    public void loadIDs(){
        try {
            List<UUID> ids = fileService.idList();
            for( UUID id : ids){
            try {
            List<PageText> list = extractionService.extract(id);
            Document doc = new Document(id, id+".pdf", 0, list);
            docStore.save(doc);
            } catch( RuntimeException e){
                log.warn("Could not load document {}: {}", id, e.getMessage());
            }
        }
        } catch (RuntimeException e){
            log.warn("Could not read the upload folder: {}", e);
        }
        
    }
}
