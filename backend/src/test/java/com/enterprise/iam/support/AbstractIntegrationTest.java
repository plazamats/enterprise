package com.enterprise.iam.support;

import com.enterprise.iam.domain.AuditAction;
import com.enterprise.iam.domain.MemberType;
import com.enterprise.iam.domain.Organization;
import com.enterprise.iam.domain.OrganizationMember;
import com.enterprise.iam.domain.User;
import com.enterprise.iam.domain.UserStatus;
import com.enterprise.iam.repository.AuditLogRepository;
import com.enterprise.iam.repository.AuditLogSpecifications;
import com.enterprise.iam.repository.OrganizationMemberRepository;
import com.enterprise.iam.repository.OrganizationRepository;
import com.enterprise.iam.repository.RoleRepository;
import com.enterprise.iam.repository.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.testcontainers.containers.PostgreSQLContainer;





@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestNotificationConfig.class)
public abstract class AbstractIntegrationTest {

    protected static final String PASSWORD = "Str0ng!Passw0rd#1";
    protected static final String CSRF_HEADER = "X-Requested-With";
    protected static final String CSRF_VALUE = "XMLHttpRequest";

    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired protected MockMvc mvc;
    @Autowired protected ObjectMapper mapper;
    @Autowired protected UserRepository userRepository;
    @Autowired protected OrganizationRepository organizationRepository;
    @Autowired protected OrganizationMemberRepository memberRepository;
    @Autowired protected RoleRepository roleRepository;
    @Autowired protected AuditLogRepository auditLogRepository;
    @Autowired protected PasswordEncoder passwordEncoder;
    @Autowired protected CapturingNotificationService notifications;


    public record Session(String accessToken, String refreshToken, UUID userId) {
    }

    protected String uniqueEmail(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8) + "@example.test";
    }

    protected Organization newOrganization(String name) {
        return organizationRepository.save(new Organization(name, "t-" + UUID.randomUUID(), false));
    }

    protected Organization platformOrganization() {
        return organizationRepository.findByPlatformTrue()
                .orElseGet(() -> organizationRepository.save(new Organization("Platform", "platform", true)));
    }

    protected User newUser(Organization org, String prefix, String roleName) {
        User user = new User(org, uniqueEmail(prefix), "Test", prefix);
        user.setPasswordHash(passwordEncoder.encode(PASSWORD));
        user.setStatus(UserStatus.ACTIVE);
        user.setEmailVerified(true);
        user.setRoles(Set.of(roleRepository.findSystemRole(roleName).orElseThrow()));
        userRepository.save(user);
        memberRepository.save(new OrganizationMember(org, user, MemberType.MEMBER));
        return user;
    }

    protected UUID roleId(String systemRoleName) {
        return roleRepository.findSystemRole(systemRoleName).orElseThrow().getId();
    }

    protected Session login(User user) throws Exception {
        return login(user.getEmail(), PASSWORD);
    }

    protected Session login(String email, String password) throws Exception {
        MvcResult result = mvc.perform(MockMvcRequestBuilders.post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(java.util.Map.of("email", email, "password", password))))
                .andReturn();
        if (result.getResponse().getStatus() != 200) {
            throw new AssertionError("Login failed for " + email + ": " + result.getResponse().getStatus()
                    + " " + result.getResponse().getContentAsString());
        }
        JsonNode body = mapper.readTree(result.getResponse().getContentAsString());
        return new Session(body.path("accessToken").asText(), refreshCookie(result), null);
    }

    protected String refreshCookie(MvcResult result) {
        for (String header : result.getResponse().getHeaders("Set-Cookie")) {
            if (header.startsWith("iam_refresh=")) {
                String value = header.substring("iam_refresh=".length(), header.indexOf(';'));
                return value.isEmpty() ? null : value;
            }
        }
        return null;
    }

    protected String json(Object value) throws Exception {
        return mapper.writeValueAsString(value);
    }

    protected JsonNode body(ResultActions actions) throws Exception {
        return mapper.readTree(actions.andReturn().getResponse().getContentAsString());
    }

    protected ResultActions apiGet(String url, Session session) throws Exception {
        return mvc.perform(withAuth(MockMvcRequestBuilders.get(url), session));
    }

    protected ResultActions apiPost(String url, Object payload, Session session) throws Exception {
        MockHttpServletRequestBuilder builder = MockMvcRequestBuilders.post(url).contentType(MediaType.APPLICATION_JSON);
        if (payload != null) {
            builder.content(json(payload));
        }
        return mvc.perform(withAuth(builder, session));
    }

    protected ResultActions apiPut(String url, Object payload, Session session) throws Exception {
        return mvc.perform(withAuth(MockMvcRequestBuilders.put(url)
                .contentType(MediaType.APPLICATION_JSON).content(json(payload)), session));
    }

    protected ResultActions apiPatch(String url, Object payload, Session session) throws Exception {
        return mvc.perform(withAuth(MockMvcRequestBuilders.patch(url)
                .contentType(MediaType.APPLICATION_JSON).content(json(payload)), session));
    }

    protected ResultActions apiDelete(String url, Session session) throws Exception {
        return mvc.perform(withAuth(MockMvcRequestBuilders.delete(url), session));
    }


    protected ResultActions cookiePost(String url, String refreshToken, boolean csrfHeader, Session bearer)
            throws Exception {
        MockHttpServletRequestBuilder builder = MockMvcRequestBuilders.post(url);
        if (refreshToken != null) {
            builder.cookie(new Cookie("iam_refresh", refreshToken));
        }
        if (csrfHeader) {
            builder.header(CSRF_HEADER, CSRF_VALUE);
        }
        return mvc.perform(withAuth(builder, bearer));
    }

    private MockHttpServletRequestBuilder withAuth(MockHttpServletRequestBuilder builder, Session session) {
        if (session != null) {
            builder.header("Authorization", "Bearer " + session.accessToken());
        }
        return builder;
    }

    protected long auditCount(AuditAction action, UUID actorId) {
        return auditLogRepository.count(AuditLogSpecifications.hasAction(action)
                .and(AuditLogSpecifications.byActor(actorId)));
    }

    protected List<User> reload(User... users) {
        return java.util.Arrays.stream(users).map(u -> userRepository.findWithAuthorities(u.getId()).orElseThrow()).toList();
    }
}
