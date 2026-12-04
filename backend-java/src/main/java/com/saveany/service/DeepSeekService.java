package com.saveany.service;

import org.springframework.stereotype.Service;

import java.util.function.Consumer;

/**
 * Backward-compatible alias for {@link OpenAiCompatibleChatService}.
 * Prefer injecting {@link OpenAiCompatibleChatService} in new code.
 */
@Service
public class DeepSeekService {

    private final OpenAiCompatibleChatService chat;

    public DeepSeekService(OpenAiCompatibleChatService chat) {
        this.chat = chat;
    }

    public void ensureConfigured() {
        chat.ensureConfigured();
    }

    public void summarizeStream(String subtitleText, String language, Consumer<String> onToken) throws Exception {
        chat.summarizeStream(subtitleText, language, onToken);
    }

    public String generateMindmap(String subtitleText, String language) throws Exception {
        return chat.generateMindmap(subtitleText, language);
    }

    public void chatStream(String subtitleText, String question, Consumer<String> onToken) throws Exception {
        chat.chatStream(subtitleText, question, onToken);
    }

    public String complete(String prompt, int maxTokens) throws Exception {
        return chat.complete(prompt, maxTokens);
    }

    public void streamPrompt(String prompt, String system, Consumer<String> onToken) throws Exception {
        chat.streamPrompt(prompt, system, onToken);
    }

    public String complete(String system, String prompt, int maxTokens, double temperature) throws Exception {
        return chat.complete(system, prompt, maxTokens, temperature);
    }
}
