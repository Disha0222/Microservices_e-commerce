package com.shopmesh.ai.provider;

public interface AiProvider {

    String getName();

    String generate(String systemPrompt, String userPrompt);
}
