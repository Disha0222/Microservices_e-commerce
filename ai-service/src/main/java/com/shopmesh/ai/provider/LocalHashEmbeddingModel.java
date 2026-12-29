package com.shopmesh.ai.provider;

import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Deterministic lightweight embedding model used only when no external LLM
 * embedding provider (Google GenAI or Ollama) is active, enabling local demos
 * and offline tests with SimpleVectorStore.
 */
public class LocalHashEmbeddingModel implements EmbeddingModel {

    private static final int DIMENSIONS = 128;

    @Override
    public EmbeddingResponse call(EmbeddingRequest request) {
        List<String> inputs = request.getInstructions();
        List<Embedding> embeddings = new ArrayList<>(inputs.size());
        for (int i = 0; i < inputs.size(); i++) {
            embeddings.add(new Embedding(embedText(inputs.get(i)), i));
        }
        return new EmbeddingResponse(embeddings);
    }

    @Override
    public float[] embed(Document document) {
        return embedText(document.getText());
    }

    @Override
    public int dimensions() {
        return DIMENSIONS;
    }

    private float[] embedText(String text) {
        float[] vec = new float[DIMENSIONS];
        if (text == null || text.isBlank()) {
            vec[0] = 1.0f;
            return vec;
        }
        String normalized = text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9\\s]", " ");
        String[] tokens = normalized.trim().split("\\s+");
        for (String token : tokens) {
            if (token.length() < 2) {
                continue;
            }
            addToken(vec, token, 1.0f);
            if (token.length() >= 4) {
                for (int i = 0; i <= token.length() - 3; i++) {
                    addToken(vec, token.substring(i, i + 3), 0.35f);
                }
            }
        }
        float norm = 0f;
        for (float v : vec) {
            norm += v * v;
        }
        if (norm > 0f) {
            float inv = (float) (1.0 / Math.sqrt(norm));
            for (int i = 0; i < vec.length; i++) {
                vec[i] *= inv;
            }
        } else {
            vec[0] = 1.0f;
        }
        return vec;
    }

    private void addToken(float[] vec, String token, float weight) {
        int idx = Math.floorMod(token.hashCode(), DIMENSIONS);
        vec[idx] += weight;
    }
}
