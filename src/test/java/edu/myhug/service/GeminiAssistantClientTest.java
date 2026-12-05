package edu.myhug.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

class GeminiAssistantClientTest {
    private final GeminiAssistantClient client = new GeminiAssistantClient();

    @Test
    void extractsCandidateTextAndIgnoresThoughtParts() {
        Map<String, Object> response =
                Map.of(
                        "candidates",
                        List.of(
                                Map.of(
                                        "content",
                                        Map.of(
                                                "parts",
                                                List.of(
                                                        Map.of(
                                                                "thought",
                                                                true,
                                                                "text",
                                                                "private reasoning"),
                                                        Map.of("text", "First sentence."),
                                                        Map.of("text", "Second sentence."))))));

        assertEquals(
                "First sentence.\nSecond sentence.", client.extractText(response).orElseThrow());
    }

    @Test
    void returnsEmptyWhenTheProviderBlocksTheAnswer() {
        assertTrue(
                client.extractText(Map.of("candidates", List.of(Map.of("finishReason", "SAFETY"))))
                        .isEmpty());
        assertTrue(client.extractText(Map.of()).isEmpty());
    }
}
