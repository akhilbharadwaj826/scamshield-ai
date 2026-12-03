package com.scamshield.rag;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.stream.IntStream;

public class NvidiaEmbeddingModel implements EmbeddingModel {

    private final RestClient restClient;
    private final String model;
    private final int dimensions;

    public NvidiaEmbeddingModel(String baseUrl, String apiKey, String model, int dimensions) {
        String normalizedBase = baseUrl.endsWith("/")
                ? baseUrl.substring(0, baseUrl.length() - 1)
                : baseUrl;
        this.restClient = RestClient.builder()
                .baseUrl(normalizedBase)
                .defaultHeader("Authorization", "Bearer " + apiKey)
                .build();
        this.model = model;
        this.dimensions=dimensions;
    }

    @Override
    public EmbeddingResponse call(EmbeddingRequest request) {
        List<String> inputs = request.getInstructions();
        return embedTexts(inputs, "query");
    }

    @Override
    public float[] embed(Document document) {
        EmbeddingResponse response = embedTexts(List.of(document.getText()), "passage");
        return response.getResult().getOutput();
    }

    private EmbeddingResponse embedTexts(List<String> inputs, String inputType) {
        NvidiaEmbeddingRequest payload = new NvidiaEmbeddingRequest(model, inputs, inputType, dimensions);
        NvidiaEmbeddingResponse body = restClient.post()
                .uri("/v1/embeddings")
                .contentType(MediaType.APPLICATION_JSON)
                .body(payload)
                .retrieve()
                .body(NvidiaEmbeddingResponse.class);

        if (body == null || body.data() == null || body.data().isEmpty()) {
            throw new IllegalStateException("Empty embedding response from NVIDIA NIM");
        }

        List<Embedding> embeddings = IntStream.range(0, body.data().size())
                .mapToObj(i -> new Embedding(body.data().get(i).embedding(), i))
                .toList();

        return new EmbeddingResponse(embeddings);
    }

    private record NvidiaEmbeddingRequest(
            String model,
            List<String> input,
            @JsonProperty("input_type") String inputType,
            int dimensions
    ) {
    }

    private record NvidiaEmbeddingResponse(List<EmbeddingData> data) {
    }

    private record EmbeddingData(
            @JsonProperty("embedding") float[] embedding,
            int index
    ) {
    }
}