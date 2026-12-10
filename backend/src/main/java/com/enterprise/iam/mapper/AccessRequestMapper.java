package com.enterprise.iam.mapper;

import com.enterprise.iam.domain.AccessRequest;
import com.enterprise.iam.domain.AccessRequestEvent;
import com.enterprise.iam.dto.AccessRequestDtos.AccessRequestDto;
import com.enterprise.iam.dto.AccessRequestDtos.EventDto;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class AccessRequestMapper {

    private final UserMapper users;

    public AccessRequestMapper(UserMapper users) {
        this.users = users;
    }

    public AccessRequestDto toDto(AccessRequest request, List<AccessRequestEvent> history) {
        return new AccessRequestDto(request.getId(), request.getOrganization().getId(),
                users.toSummary(request.getRequester()), users.toSummary(request.getReviewer()),
                request.getResourceName(), request.getAccessLevel(), request.getJustification(), request.getStatus(),
                request.getDecisionComment(), request.getReviewedAt(), request.getCreatedAt(),
                history == null ? null : history.stream().map(this::toDto).toList());
    }

    public EventDto toDto(AccessRequestEvent event) {
        return new EventDto(event.getId(), event.getEventType(), users.toSummary(event.getAuthor()),
                event.getBody(), event.getCreatedAt());
    }
}
