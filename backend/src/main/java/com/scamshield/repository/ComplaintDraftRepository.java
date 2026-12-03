package com.scamshield.repository;

import com.scamshield.model.ComplaintDraft;
import com.scamshield.model.ComplaintStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import javax.swing.text.html.Option;
import java.util.Optional;
import java.util.UUID;

public interface ComplaintDraftRepository extends JpaRepository<ComplaintDraft, UUID> {
    Optional<ComplaintDraft> findFirstByRedactedSummaryAndStatusOrderByIdDesc(
            String redactedSummary, ComplaintStatus status);
}
