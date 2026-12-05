package com.neuralmap.backend.chat;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** The model's answer exactly as returned: not checked yet. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RawChatAnswer(String answer, Boolean supported, List<Integer> pages) {
}
