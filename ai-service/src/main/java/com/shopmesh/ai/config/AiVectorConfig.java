package com.shopmesh.ai.config;

import com.shopmesh.ai.provider.LocalHashEmbeddingModel;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.File;

@Configuration
public class AiVectorConfig {

    @Bean
    @ConditionalOnMissingBean(EmbeddingModel.class)
    public EmbeddingModel localFallbackEmbeddingModel() {
        return new LocalHashEmbeddingModel();
    }

    @Bean
    public SimpleVectorStore simpleVectorStore(
            EmbeddingModel embeddingModel,
            @Value("${app.ai.vector-store-path:data/vector-store.json}") String vectorStorePath) {
        SimpleVectorStore store = SimpleVectorStore.builder(embeddingModel).build();
        File file = new File(vectorStorePath);
        if (file.exists() && file.isFile() && file.length() > 0) {
            try {
                store.load(file);
            } catch (Exception ignored) {
                // Corrupt or incompatible prior vector file will be rebuilt by scheduled/manual reindex.
            }
        }
        return store;
    }
}
