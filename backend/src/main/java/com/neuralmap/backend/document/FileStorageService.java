package com.neuralmap.backend.document;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.neuralmap.backend.exception.DocumentStorageException;

@Service
public class FileStorageService {

    private final Path uploadDir;

    public FileStorageService(@Value("${app.upload-dir}") String uploadDir) {
        this.uploadDir = Path.of(uploadDir);
    }
    
    public UUID save(MultipartFile file)   {
        UUID id = UUID.randomUUID();
        try (InputStream content = file.getInputStream()){
            Files.createDirectories(uploadDir);
            Path filePath = uploadDir.resolve(id + ".pdf");
            Files.copy(content, filePath);
        } catch (IOException e){
            throw new DocumentStorageException("There is a problem saving the document.", e);
        }
        return id;
        
    }
    /** SHA-256 fingerprint of an uploaded file: the same bytes always give the same 64-character text. */
    public String hash(MultipartFile file) {
        try (InputStream content = file.getInputStream()) {
            return hash(content);
        } catch (IOException e) {
            throw new DocumentStorageException("There is a problem reading the document.", e);
        }
    }

    /** Fingerprint of a PDF that is already saved (for files from before fingerprints existed). */
    public String hash(UUID id) {
        try (InputStream content = Files.newInputStream(uploadDir.resolve(id + ".pdf"))) {
            return hash(content);
        } catch (IOException e) {
            throw new DocumentStorageException("There is a problem reading the document.", e);
        }
    }

    private String hash(InputStream content) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            // reads the stream in pieces, so a big PDF is never fully in memory
            try (DigestInputStream in = new DigestInputStream(content, digest)) {
                in.transferTo(OutputStream.nullOutputStream());
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is always available in Java", e);
        }
    }

    public void delete(UUID id){
        try {
            Files.deleteIfExists(uploadDir.resolve(id+".pdf"));
        } catch (IOException ex) {
           throw new DocumentStorageException("There is a problem deleting the document.", ex);
        }
    }

    public List<UUID> idList(){
        if(!Files.exists(uploadDir)) return List.of();
        try(Stream<Path> files = Files.list(uploadDir)){
            List<UUID> ids = new ArrayList<>();
            for(Path file : files.toList()){
                String name = file.getFileName().toString();
                if(!name.endsWith(".pdf")){
                    continue;
                }
                String idText = name.substring(0, name.length()-4);
                try {
                    ids.add(UUID.fromString(idText));
                } catch (IllegalArgumentException e) {
                    // not one of our files, ignore it
                }
            }
            return ids;
        } catch(IOException e){
            throw new DocumentStorageException("There is a problem reading the upload folder", e);
        }
    }
}
