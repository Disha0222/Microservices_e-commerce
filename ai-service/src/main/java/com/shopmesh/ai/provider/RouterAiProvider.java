package com.shopmesh.ai.provider;

import com.shopmesh.ai.exception.AiUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.stereotype.Component;

@Component
public class RouterAiProvider implements AiProvider {

    private static final Logger log = LoggerFactory.getLogger(RouterAiProvider.class);

    private final ChatModel chatModel;
    private final FallbackDemoAiProvider fallbackDemoAiProvider;
    private final CircuitBreakerFactory<?, ?> circuitBreakerFactory;
    private final String configuredProvider;

    public RouterAiProvider(
            ObjectProvider<ChatModel> chatModelProvider,
            FallbackDemoAiProvider fallbackDemoAiProvider,
            CircuitBreakerFactory<?, ?> circuitBreakerFactory,
            @Value("${app.ai.provider:demo}") String configuredProvider) {
        this.chatModel = chatModelProvider.getIfAvailable();
        this.fallbackDemoAiProvider = fallbackDemoAiProvider;
        this.circuitBreakerFactory = circuitBreakerFactory;
        this.configuredProvider = configuredProvider;
    }

    @Override
    public String getName() {
        return chatModel != null ? configuredProvider : "demo-fallback";
    }

    @Override
    public String generate(String systemPrompt, String userPrompt) {
        if (chatModel == null) {
            return fallbackDemoAiProvider.generate(systemPrompt, userPrompt);
        }

        return circuitBreakerFactory.create("aiModel").run(
                () -> ChatClient.create(chatModel)
                        .prompt()
                        .system(systemPrompt)
                        .user(userPrompt)
                        .call()
                        .content(),
                throwable -> {
                    log.error("AI model call failed for provider={}: {}", configuredProvider, throwable.getMessage());
                    throw new AiUnavailableException("AI model service is temporarily unavailable", throwable);
                }
        );
    }
}
