package com.neuralmap.backend.document;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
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
    private final MetadataStore metadataStore;
    private final ApplicationEventPublisher events;
    private static final Logger log = LoggerFactory.getLogger(DocumentService.class);
    public DocumentService(FileStorageService fileService, TextExtractionService extractionService, DocumentStore docStore,
                           MetadataStore metadataStore, ApplicationEventPublisher events){
        this.fileService = fileService;
        this.extractionService = extractionService;
        this.docStore = docStore;
        this.metadataStore = metadataStore;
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

    /**
     * Saves and reads a new PDF, then starts the AI processing.
     * If exactly the same file was uploaded before, nothing is saved: the existing document is returned.
     */
    public UploadResult upload(MultipartFile file){
        validate(file);
        String hash = fileService.hash(file);
        var existing = docStore.findByHash(hash);
        if (existing.isPresent()) {
            return new UploadResult(existing.get(), true);
        }
        List<PageText> list;
        Document doc;
        UUID id = fileService.save(file);
        try{
            list = extractionService.extract(id);
            // the browser may send no file name; fall back to a neutral one
            String fileName = file.getOriginalFilename() == null || file.getOriginalFilename().isBlank()
                    ? "document.pdf" : file.getOriginalFilename();
            doc = new Document(id, fileName, file.getSize(), list);
            metadataStore.save(id, new DocumentMetadata(fileName, file.getSize(), hash));
            docStore.save(doc);
            docStore.saveHash(id, hash);
        } catch(RuntimeException e){
            fileService.delete(id);
            throw e;
        }
        // Tell the rest of the app (the AI processing) that a new document is ready.
        // Outside the try: a problem there must not delete the already saved upload.
        events.publishEvent(new DocumentUploadedEvent(doc));
        return new UploadResult(doc, false);
        
    }

    public Document get(UUID id){
        Document doc = docStore.find(id).orElseThrow(()-> new DocumentNotFoundException("The Document cannot be found in the storage"));
        return doc;
    }
    
    /** All loaded documents, sorted by file name. */
    public List<Document> list() {
        return docStore.findAll().stream()
                .sorted(Comparator.comparing(Document::fileName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    /** Removes the document from memory and deletes its PDF and metadata file. */
    public void delete(UUID id) {
        get(id); // 404 for unknown ids
        docStore.remove(id);
        metadataStore.delete(id);
        fileService.delete(id);
    }

    @EventListener(ApplicationReadyEvent.class)
    public void loadIDs(){
        try {
            List<UUID> ids = fileService.idList();
            for( UUID id : ids){
            try {
            List<PageText> list = extractionService.extract(id);
            // original name and size from <id>.meta.json; older uploads without it get the id as name
            DocumentMetadata meta = metadataStore.find(id).orElse(new DocumentMetadata(id + ".pdf", 0, null));
            if (meta.contentHash() == null) {
                // saved before fingerprints existed: compute it once and keep it in the meta file
                meta = new DocumentMetadata(meta.fileName(), meta.sizeBytes(), fileService.hash(id));
                metadataStore.save(id, meta);
            }
            Document doc = new Document(id, meta.fileName(), meta.sizeBytes(), list);
            docStore.save(doc);
            docStore.saveHash(id, meta.contentHash());
            } catch( RuntimeException e){
                log.warn("Could not load document {}: {}", id, e.getMessage());
            }
        }
        } catch (RuntimeException e){
            log.warn("Could not read the upload folder: {}", e);
        }
        
    }
}
