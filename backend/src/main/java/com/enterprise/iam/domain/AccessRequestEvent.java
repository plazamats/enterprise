package com.enterprise.iam.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;


@Entity
@Table(name = "access_request_events")
public class AccessRequestEvent extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "access_request_id", nullable = false, updatable = false)
    private AccessRequest accessRequest;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "author_id", nullable = false, updatable = false)
    private User author;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 20, updatable = false)
    private AccessRequestEventType eventType;

    @Column(columnDefinition = "text", updatable = false)
    private String body;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected AccessRequestEvent() {
    }

    public AccessRequestEvent(AccessRequest accessRequest, User author, AccessRequestEventType eventType, String body) {
        this.accessRequest = accessRequest;
        this.author = author;
        this.eventType = eventType;
        this.body = body;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }

    public AccessRequest getAccessRequest() {
        return accessRequest;
    }

    public User getAuthor() {
        return author;
    }

    public AccessRequestEventType getEventType() {
        return eventType;
    }

    public String getBody() {
        return body;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
