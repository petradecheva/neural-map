package com.neuralmap.backend.chat;

import java.util.UUID;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Questions about a processed document (PRD FR-09). */
@RestController
public class ChatController {

    private final ChatService chat;

    public ChatController(ChatService chat) {
        this.chat = chat;
    }

    /** @RequestBody: the JSON body {"question": "...", "conceptId": "..."} is turned into a ChatRequest. */
    @PostMapping("/api/documents/{id}/chat")
    public ChatAnswer ask(@PathVariable UUID id, @RequestBody ChatRequest request) {
        return chat.ask(id, request);
    }
}
