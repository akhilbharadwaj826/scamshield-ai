package com.scamshield.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.scamshield.dto.ExtractedIndicatorDto;

import java.util.List;

final class EvidenceSnapshotCodec {
    private static final TypeReference<List<ExtractedIndicatorDto>> INDICATORS = new TypeReference<>() {};

    private EvidenceSnapshotCodec() {
    }

    static String encode(ObjectMapper mapper, List<ExtractedIndicatorDto> indicators) {
        try {
            return mapper.writeValueAsString(EvidencePrivacy.maskIndicators(indicators));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to store evidence indicators", ex);
        }
    }

    static List<ExtractedIndicatorDto> decode(ObjectMapper mapper, String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return EvidencePrivacy.maskIndicators(mapper.readValue(json, INDICATORS));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to read evidence indicators", ex);
        }
    }
}
