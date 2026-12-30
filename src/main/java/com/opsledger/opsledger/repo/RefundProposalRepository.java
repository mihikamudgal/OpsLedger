package com.opsledger.opsledger.repo;

import com.opsledger.opsledger.entity.RefundProposal;
import com.opsledger.opsledger.entity.enums.ProposalStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface RefundProposalRepository extends JpaRepository<RefundProposal, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM RefundProposal p WHERE p.id = :id")
    Optional<RefundProposal> findByIdForUpdate(@Param("id") String id);

    Optional<RefundProposal> findByIdempotencyKey(String idempotencyKey);

    List<RefundProposal> findByConversationIdAndStatus(String conversationId, ProposalStatus status);

    List<RefundProposal> findAllByOrderByCreatedAtDesc();
}
