package com.ticket.system.chatbot.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.TextReader;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.ResourcePatternResolver;

import java.util.ArrayList;
import java.util.List;

@Configuration
@Slf4j
public class KnowledgeIngestionConfig {

    @Bean
    public ApplicationRunner ingestKnowledge(VectorStore vectorStore,
                                             ResourcePatternResolver resourceResolver) {

        return args -> {
            Resource[] resources = resourceResolver.getResources("classpath:/knowledge/*.md");

            List<Document> documents = new ArrayList<>();
            for (Resource resource : resources) {
                TextReader reader = new TextReader(resource);
                reader.getCustomMetadata().put("source", resource.getFilename());
                documents.addAll(reader.read());
            }

            TokenTextSplitter splitter = TokenTextSplitter.builder()
                    .withChunkSize(500)
                    .withMinChunkSizeChars(100)
                    .build();

            List<Document> chunks = splitter.apply(documents);
            vectorStore.add(chunks);
            log.info("Knowledge ingestion completed. Documents: {}, chunks: {}", documents.size(), chunks.size()
            );
        };
    }
}
