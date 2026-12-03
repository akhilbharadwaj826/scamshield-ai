package com.scamshield.service;

import com.scamshield.dto.ExtractedIndicatorDto;
import com.scamshield.model.IndicatorType;
import com.scamshield.model.ScamIndicator;
import com.scamshield.repository.ScamIndicatorRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IndicatorExtractorServiceTest {

    @Mock
    private ScamIndicatorRepository indicatorRepository;

    @InjectMocks
    private IndicatorExtractorService extractorService;

    @Test
    void extractsCleanUrlDomainPhoneAndUpiWithoutMarkdownLeak() {
        when(indicatorRepository.findByIndicatorTypeAndIndicatorValue(any(), any()))
                .thenReturn(Optional.empty());
        when(indicatorRepository.save(any(ScamIndicator.class)))
                .thenAnswer(invocation -> {
                    ScamIndicator saved = invocation.getArgument(0);
                    saved.setReportedCount(1);
                    return saved;
                });

        String message = "Click [http://sbi-kyc-update24.xyz](http://sbi-kyc-update24.xyz), pay fraud@okicici, or call 9876543219.";
        List<ExtractedIndicatorDto> indicators = extractorService.extractAndRecord(message);

        assertThat(indicators).extracting(ExtractedIndicatorDto::type, ExtractedIndicatorDto::value)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple(IndicatorType.URL, "http://sbi-kyc-update24.xyz"),
                        org.assertj.core.groups.Tuple.tuple(IndicatorType.DOMAIN, "sbi-kyc-update24.xyz"),
                        org.assertj.core.groups.Tuple.tuple(IndicatorType.UPI_ID, "fraud@okicici"),
                        org.assertj.core.groups.Tuple.tuple(IndicatorType.PHONE, "+919876543219")
                );
    }

    @Test
    void incrementsReportedCountWhenIndicatorAlreadyExists() {
        ScamIndicator existing = new ScamIndicator(IndicatorType.PHONE, "+919123456780");
        existing.setReportedCount(1);

        when(indicatorRepository.findByIndicatorTypeAndIndicatorValue(IndicatorType.PHONE, "+919123456780"))
                .thenReturn(Optional.of(existing));
        when(indicatorRepository.save(existing)).thenReturn(existing);

        List<ExtractedIndicatorDto> result = extractorService.extractAndRecord("Call 9123456780 now.");

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().reportedCount()).isEqualTo(2);
    }
}