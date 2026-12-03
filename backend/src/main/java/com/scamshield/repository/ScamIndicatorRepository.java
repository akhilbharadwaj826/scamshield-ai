package com.scamshield.repository;

import com.scamshield.model.IndicatorType;
import com.scamshield.model.ScamIndicator;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ScamIndicatorRepository extends JpaRepository<ScamIndicator, UUID> {
    Optional<ScamIndicator> findByIndicatorTypeAndIndicatorValue(
            IndicatorType indicatorType,
            String indicatorValue);
}
