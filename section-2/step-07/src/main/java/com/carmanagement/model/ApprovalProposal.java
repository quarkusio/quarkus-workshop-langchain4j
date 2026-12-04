package com.carmanagement.model;

import io.quarkus.hibernate.orm.panache.PanacheEntity;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Column;
import java.time.LocalDateTime;

@Entity
public class ApprovalProposal extends PanacheEntity {

    @Column(nullable = false)
    public Integer carNumber;

    public String carMake;

    public String carModel;

    public Integer carYear;

    public String carValue;

    @Column(nullable = false, columnDefinition = "TEXT")
    public String proposedDisposition;

    @Column(columnDefinition = "TEXT")
    public String dispositionReason;

    @Column(columnDefinition = "TEXT")
    public String carCondition;

    @Column(columnDefinition = "TEXT")
    public String rentalFeedback;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    public ApprovalStatus status = ApprovalStatus.PENDING;

    @Column(columnDefinition = "TEXT")
    public String decision;

    @Column(columnDefinition = "TEXT")
    public String approvalReason;

    public String approvedBy;

    @Column(nullable = false)
    public LocalDateTime createdAt = LocalDateTime.now();

    public LocalDateTime decidedAt;

    public static ApprovalProposal findPendingByCarNumber(Integer carNumber) {
        return find("carNumber = ?1 and status = ?2", carNumber, ApprovalStatus.PENDING).firstResult();
    }

    public static java.util.List<ApprovalProposal> findAllPending() {
        return find("status", ApprovalStatus.PENDING).list();
    }

    public enum ApprovalStatus {
        PENDING,
        APPROVED,
        REJECTED
    }
}
