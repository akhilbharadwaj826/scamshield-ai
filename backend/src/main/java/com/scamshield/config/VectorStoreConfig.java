package com.scamshield.config;

import com.scamshield.rag.NvidiaEmbeddingModel;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

@Configuration
public class VectorStoreConfig {

    @Bean
    public EmbeddingModel nvidiaEmbeddingModel(
            @Value("${app.nvidia.base-url:https://integrate.api.nvidia.com}") String baseUrl,
            @Value("${NVIDIA_API_KEY:}") String apiKey,
            @Value("${app.nvidia.embedding-model:nvidia/nemotron-3.5-embed-1b}") String model,
            @Value("${app.nvidia.embedding-dimensions:1024}") int dimensions
    ) {
        return new NvidiaEmbeddingModel(baseUrl, apiKey, model, dimensions);
    }

    @Bean
    public VectorStore vectorStore(
            JdbcTemplate jdbcTemplate,
            EmbeddingModel nvidiaEmbeddingModel,
            @Value("${spring.ai.vectorstore.pgvector.dimensions:1024}") int dimensions
    ) {
        return PgVectorStore.builder(jdbcTemplate, nvidiaEmbeddingModel)
                .dimensions(dimensions)
                .distanceType(PgVectorStore.PgDistanceType.COSINE_DISTANCE)
                .indexType(PgVectorStore.PgIndexType.HNSW)
                .initializeSchema(true)
                .build();
    }
}