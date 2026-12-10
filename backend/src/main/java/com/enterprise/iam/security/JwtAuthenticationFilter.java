package com.enterprise.iam.security;

import com.enterprise.iam.util.ErrorResponses;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.web.filter.OncePerRequestFilter;





public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(JwtAuthenticationFilter.class);

    private final JwtService jwtService;
    private final TokenDenyList denyList;
    private final PrincipalLoader principalLoader;
    private final ObjectMapper mapper;

    public JwtAuthenticationFilter(JwtService jwtService, TokenDenyList denyList,
                                   PrincipalLoader principalLoader, ObjectMapper mapper) {
        this.jwtService = jwtService;
        this.denyList = denyList;
        this.principalLoader = principalLoader;
        this.mapper = mapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.regionMatches(true, 0, "Bearer ", 0, 7)) {
            String token = header.substring(7).trim();
            try {
                JwtService.AccessClaims claims = jwtService.parseAccessToken(token);
                if (!denyList.isDenied(claims.jti(), claims.sessionId())) {
                    Optional<IamUserPrincipal> loaded =
                            principalLoader.load(claims.userId(), claims.sessionId(), claims.jti());
                    if (loaded.isPresent() && loaded.get().isEnabled() && loaded.get().isAccountNonLocked()) {
                        IamUserPrincipal principal = loaded.get();
                        if (principal.isMfaEnrollmentPending() && !isEnrollmentPath(request.getRequestURI())) {
                            ErrorResponses.write(response, mapper, HttpStatus.FORBIDDEN, "MFA_ENROLLMENT_REQUIRED",
                                    "Your organization requires multi-factor authentication. Enable it in Security settings.");
                            return;
                        }
                        UsernamePasswordAuthenticationToken authentication =
                                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
                        authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                        SecurityContextHolder.getContext().setAuthentication(authentication);
                    }
                }
            } catch (JwtException | IllegalArgumentException e) {
                log.debug("Rejected bearer token: {}", e.getClass().getSimpleName());
            }
        }
        chain.doFilter(request, response);
    }

    private static boolean isEnrollmentPath(String path) {
        return path.startsWith("/api/v1/me") || path.startsWith("/api/v1/mfa") || path.startsWith("/api/v1/auth");
    }
}
