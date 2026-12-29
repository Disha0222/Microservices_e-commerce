package com.shopmesh.ai.config;

import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class AiProviderEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    private static final List<String> UNUSED_GOOGLE_MODALITIES = List.of(
            "org.springframework.ai.model.google.genai.autoconfigure.image.GoogleGenAiImageConnectionAutoConfiguration",
            "org.springframework.ai.model.google.genai.autoconfigure.image.GoogleGenAiImageAutoConfiguration",
            "org.springframework.ai.model.google.genai.autoconfigure.tts.GoogleGenAiTextToSpeechConnectionAutoConfiguration",
            "org.springframework.ai.model.google.genai.autoconfigure.tts.GoogleGenAiTextToSpeechAutoConfiguration",
            "org.springframework.ai.model.google.genai.autoconfigure.transcription.GoogleGenAiTranscriptionConnectionAutoConfiguration",
            "org.springframework.ai.model.google.genai.autoconfigure.transcription.GoogleGenAiTranscriptionAutoConfiguration",
            "org.springframework.ai.model.google.genai.autoconfigure.decision.GoogleGenAiDecisionConnectionAutoConfiguration",
            "org.springframework.ai.model.google.genai.autoconfigure.decision.GoogleGenAiDecisionAutoConfiguration"
    );

    private static final List<String> GOOGLE_CHAT_AND_EMBEDDING = List.of(
            "org.springframework.ai.model.google.genai.autoconfigure.chat.GoogleGenAiChatAutoConfiguration",
            "org.springframework.ai.model.google.genai.autoconfigure.embedding.GoogleGenAiEmbeddingConnectionAutoConfiguration",
            "org.springframework.ai.model.google.genai.autoconfigure.embedding.GoogleGenAiTextEmbeddingAutoConfiguration"
    );

    private static final List<String> OLLAMA_AUTOCONFIGS = List.of(
            "org.springframework.ai.model.ollama.autoconfigure.OllamaApiAutoConfiguration",
            "org.springframework.ai.model.ollama.autoconfigure.OllamaChatAutoConfiguration",
            "org.springframework.ai.model.ollama.autoconfigure.OllamaEmbeddingAutoConfiguration",
            "org.springframework.ai.model.ollama.autoconfigure.OllamaDecisionAutoConfiguration"
    );

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        String provider = environment.getProperty("AI_PROVIDER",
                environment.getProperty("app.ai.provider", "demo")).trim().toLowerCase();
        String apiKey = environment.getProperty("AI_API_KEY",
                environment.getProperty("app.ai.api-key", "")).trim();
        String model = environment.getProperty("AI_MODEL",
                environment.getProperty("app.ai.model", "")).trim();
        String embeddingModel = environment.getProperty("AI_EMBEDDING_MODEL",
                environment.getProperty("app.ai.embedding-model", "")).trim();

        Map<String, Object> overrides = new HashMap<>();
        List<String> excludes = new ArrayList<>(UNUSED_GOOGLE_MODALITIES);

        String existingExcludes = environment.getProperty("spring.autoconfigure.exclude", "");
        if (!existingExcludes.isBlank()) {
            for (String s : existingExcludes.split(",")) {
                String trimmed = s.trim();
                if (!trimmed.isEmpty() && !excludes.contains(trimmed)) {
                    excludes.add(trimmed);
                }
            }
        }

        if ("google-genai".equals(provider) && !apiKey.isEmpty()) {
            overrides.put("spring.ai.model.chat", "google-genai");
            overrides.put("spring.ai.model.embedding", "google-genai");
            overrides.put("spring.ai.model.embedding.text", "google-genai");
            overrides.put("spring.ai.google.genai.api-key", apiKey);
            overrides.put("spring.ai.google.genai.embedding.api-key", apiKey);
            if (!model.isEmpty()) {
                overrides.put("spring.ai.google.genai.chat.options.model", model);
            }
            if (!embeddingModel.isEmpty()) {
                overrides.put("spring.ai.google.genai.embedding.text.options.model", embeddingModel);
            }
            excludes.addAll(OLLAMA_AUTOCONFIGS);
        } else if ("ollama".equals(provider)) {
            overrides.put("spring.ai.model.chat", "ollama");
            overrides.put("spring.ai.model.embedding", "ollama");
            overrides.put("spring.ai.model.embedding.text", "ollama");
            if (!model.isEmpty()) {
                overrides.put("spring.ai.ollama.chat.options.model", model);
            }
            if (!embeddingModel.isEmpty()) {
                overrides.put("spring.ai.ollama.embedding.options.model", embeddingModel);
            }
            excludes.addAll(GOOGLE_CHAT_AND_EMBEDDING);
        } else {
            overrides.put("spring.ai.model.chat", "none");
            overrides.put("spring.ai.model.embedding", "none");
            overrides.put("spring.ai.model.embedding.text", "none");
            excludes.addAll(GOOGLE_CHAT_AND_EMBEDDING);
            excludes.addAll(OLLAMA_AUTOCONFIGS);
        }

        overrides.put("spring.autoconfigure.exclude", String.join(",", excludes));
        environment.getPropertySources().addFirst(new MapPropertySource("shopmeshAiProviderOverrides", overrides));
    }
}
