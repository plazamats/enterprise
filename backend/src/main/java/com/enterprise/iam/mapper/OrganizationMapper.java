package com.enterprise.iam.mapper;

import com.enterprise.iam.domain.Organization;
import com.enterprise.iam.domain.OrganizationMember;
import com.enterprise.iam.dto.OrganizationDtos.MemberDto;
import com.enterprise.iam.dto.OrganizationDtos.OrganizationDto;
import org.springframework.stereotype.Component;

@Component
public class OrganizationMapper {

    public OrganizationDto toDto(Organization org, Long memberCount) {
        return new OrganizationDto(org.getId(), org.getName(), org.getSlug(), org.getStatus(), org.isPlatform(),
                org.isMfaRequired(), org.getAllowedEmailDomain(), memberCount, org.getCreatedAt());
    }

    public MemberDto toDto(OrganizationMember member) {
        return new MemberDto(member.getUser().getId(), member.getUser().getEmail(), member.getUser().getFullName(),
                member.getMemberType(), member.getUser().getStatus(), member.getJoinedAt());
    }
}
