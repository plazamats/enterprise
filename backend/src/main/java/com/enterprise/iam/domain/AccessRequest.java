package com.enterprise.iam.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "access_requests")
public class AccessRequest extends AuditedEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false, updatable = false)
    private Organization organization;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "requester_id", nullable = false, updatable = false)
    private User requester;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewer_id")
    private User reviewer;

    @Column(name = "resource_name", nullable = false, length = 150)
    private String resourceName;

    @Enumerated(EnumType.STRING)
    @Column(name = "access_level", nullable = false, length = 20)
    private AccessLevel accessLevel;

    @Column(nullable = false, columnDefinition = "text")
    private String justification;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AccessRequestStatus status = AccessRequestStatus.PENDING;

    @Column(name = "decision_comment", columnDefinition = "text")
    private String decisionComment;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    protected AccessRequest() {
    }

    public AccessRequest(Organization organization, User requester, String resourceName,
                         AccessLevel accessLevel, String justification) {
        this.organization = organization;
        this.requester = requester;
        this.resourceName = resourceName;
        this.accessLevel = accessLevel;
        this.justification = justification;
    }

    public void decide(AccessRequestStatus newStatus, User reviewer, String comment) {
        this.status = newStatus;
        this.reviewer = reviewer;
        this.decisionComment = comment;
        this.reviewedAt = Instant.now();
    }

    public void cancel() {
        this.status = AccessRequestStatus.CANCELLED;
    }

    public Organization getOrganization() {
        return organization;
    }

    public User getRequester() {
        return requester;
    }

    public User getReviewer() {
        return reviewer;
    }

    public String getResourceName() {
        return resourceName;
    }

    public AccessLevel getAccessLevel() {
        return accessLevel;
    }

    public String getJustification() {
        return justification;
    }

    public AccessRequestStatus getStatus() {
        return status;
    }

    public String getDecisionComment() {
        return decisionComment;
    }

    public Instant getReviewedAt() {
        return reviewedAt;
    }
}
