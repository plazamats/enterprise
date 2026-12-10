package com.enterprise.iam.util;

import java.util.Set;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;


public final class PageRequests {

    public static final int MAX_SIZE = 100;

    private PageRequests() {
    }

    public static Pageable of(int page, int size, String sortBy, String direction,
                              Set<String> allowedSortFields, String defaultSortField) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_SIZE);
        String field = sortBy != null && allowedSortFields.contains(sortBy) ? sortBy : defaultSortField;
        Sort.Direction dir = "asc".equalsIgnoreCase(direction) ? Sort.Direction.ASC : Sort.Direction.DESC;
        if (sortBy == null && direction == null) {
            dir = Sort.Direction.DESC;
        }
        return PageRequest.of(safePage, safeSize, Sort.by(dir, field).and(Sort.by(Sort.Direction.ASC, "id")));
    }
}
