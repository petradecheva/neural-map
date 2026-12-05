package com.neuralmap.backend.document;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.neuralmap.backend.exception.DocumentStorageException;
import com.neuralmap.backend.storage.JsonFiles;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/** Saves and loads <id>.meta.json next to the uploaded PDF. */
@Component
public class MetadataStore {

    private static final Logger log = LoggerFactory.getLogger(MetadataStore.class);

    private final Path uploadDir;
    private final JsonMapper jsonMapper;

    public MetadataStore(@Value("${app.upload-dir}") String uploadDir, JsonMapper jsonMapper) {
        this.uploadDir = Path.of(uploadDir);
        this.jsonMapper = jsonMapper;
    }

    public void save(UUID id, DocumentMetadata metadata) {
        try {
            JsonFiles.write(jsonMapper, file(id), metadata);
        } catch (IOException | JacksonException e) {
            throw new DocumentStorageException("There is a problem saving the document information.", e);
        }
    }

    public void delete(UUID id) {
        try {
            Files.deleteIfExists(file(id));
        } catch (IOException e) {
            throw new DocumentStorageException("There is a problem deleting the document information.", e);
        }
    }

    /** The saved metadata, or empty if there is no file (older uploads) or it can't be read. */
    public Optional<DocumentMetadata> find(UUID id) {
        Path file = file(id);
        if (!Files.exists(file)) {
            return Optional.empty();
        }
        try {
            return Optional.of(JsonFiles.read(jsonMapper, file, DocumentMetadata.class));
        } catch (IOException | JacksonException e) {
            log.warn("Could not read {}: {}", file, e.getMessage());
            return Optional.empty();
        }
    }

    private Path file(UUID id) {
        return uploadDir.resolve(id + ".meta.json");
    }
}
