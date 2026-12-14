package com.ticket.system.chatbot.config;

import org.springframework.ai.google.genai.text.GoogleGenAiTextEmbeddingModel;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RagConfiguration {

    @Bean
    public VectorStore vectorStore(GoogleGenAiTextEmbeddingModel embeddingModel) {

        return SimpleVectorStore.builder(embeddingModel)
                .build();
    }
}
