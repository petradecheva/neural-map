package com.neuralmap.backend.storage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import tools.jackson.databind.json.JsonMapper;

/** Small helpers to save and load JSON files safely. */
public final class JsonFiles {

    private JsonFiles() {
    }

    /**
     * Writes the value as JSON. It first writes a temporary file and then renames it in one step,
     * so a crash in the middle can never leave a half-written file behind.
     */
    public static void write(JsonMapper mapper, Path file, Object value) throws IOException {
        Files.createDirectories(file.getParent());
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temp, mapper.writeValueAsString(value));
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    /** Reads a JSON file into the given type. Throws if it is missing or not valid JSON. */
    public static <T> T read(JsonMapper mapper, Path file, Class<T> type) throws IOException {
        return mapper.readValue(Files.readString(file), type);
    }
}
