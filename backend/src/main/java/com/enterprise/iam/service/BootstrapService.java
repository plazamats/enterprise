package com.enterprise.iam.service;

import com.enterprise.iam.config.AppProperties;
import com.enterprise.iam.domain.MemberType;
import com.enterprise.iam.domain.Organization;
import com.enterprise.iam.domain.OrganizationMember;
import com.enterprise.iam.domain.User;
import com.enterprise.iam.domain.UserStatus;
import com.enterprise.iam.repository.OrganizationMemberRepository;
import com.enterprise.iam.repository.OrganizationRepository;
import com.enterprise.iam.repository.RoleRepository;
import com.enterprise.iam.repository.UserRepository;
import com.enterprise.iam.validation.PasswordPolicy;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;






@Component
public class BootstrapService implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(BootstrapService.class);

    private final AppProperties properties;
    private final OrganizationRepository organizations;
    private final OrganizationMemberRepository members;
    private final UserRepository users;
    private final RoleRepository roles;
    private final PasswordEncoder passwordEncoder;

    public BootstrapService(AppProperties properties, OrganizationRepository organizations,
                            OrganizationMemberRepository members, UserRepository users, RoleRepository roles,
                            PasswordEncoder passwordEncoder) {
        this.properties = properties;
        this.organizations = organizations;
        this.members = members;
        this.users = users;
        this.roles = roles;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(ApplicationArguments args) {
        createSuperAdminIfConfigured();
    }

    @Transactional
    public void createSuperAdminIfConfigured() {
        AppProperties.Bootstrap config = properties.bootstrap();
        String email = config.superAdminEmail();
        String password = config.superAdminPassword();
        if (email == null || email.isBlank() || password == null || password.isBlank()) {
            log.info("No bootstrap super admin configured. Set BOOTSTRAP_SUPERADMIN_EMAIL and "
                    + "BOOTSTRAP_SUPERADMIN_PASSWORD to create one.");
            return;
        }
        if (password.toLowerCase(Locale.ROOT).contains("replace-with") || email.toLowerCase(Locale.ROOT).contains("replace-with")) {
            log.warn("Bootstrap super admin variables still contain placeholders. Skipping.");
            return;
        }
        String normalized = AuthService.normalizeEmail(email);
        if (users.existsByEmail(normalized)) {
            return;
        }
        List<String> problems = PasswordPolicy.violations(password, normalized);
        if (!problems.isEmpty()) {
            log.error("BOOTSTRAP_SUPERADMIN_PASSWORD does not meet the password policy: {}", String.join(". ", problems));
            return;
        }
        Organization platform = organizations.findByPlatformTrue()
                .orElseGet(() -> organizations.save(new Organization("Platform", "platform", true)));
        User user = new User(platform, normalized, config.superAdminFirstName(), config.superAdminLastName());
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setStatus(UserStatus.ACTIVE);
        user.setEmailVerified(true);
        user.setPasswordChangedAt(Instant.now());
        user.setRoles(Set.of(roles.findSystemRole("SUPER_ADMIN")
                .orElseThrow(() -> new IllegalStateException("System role SUPER_ADMIN is missing"))));
        users.save(user);
        members.save(new OrganizationMember(platform, user, MemberType.OWNER));
        log.info("Created bootstrap super admin {}", normalized);
    }
}
