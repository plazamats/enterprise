package com.enterprise.iam.security;

import com.enterprise.iam.config.AppProperties;
import com.enterprise.iam.exception.ApiException;
import com.enterprise.iam.util.ClientInfo;
import com.enterprise.iam.util.ErrorResponses;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.web.filter.OncePerRequestFilter;


public class RateLimitFilter extends OncePerRequestFilter {

    private final RateLimiter limiter;
    private final AppProperties.RateLimit config;
    private final ObjectMapper mapper;

    public RateLimitFilter(RateLimiter limiter, AppProperties properties, ObjectMapper mapper) {
        this.limiter = limiter;
        this.config = properties.rateLimit();
        this.mapper = mapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/") || "OPTIONS".equals(request.getMethod());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = request.getRequestURI();
        boolean post = "POST".equals(request.getMethod());
        String bucket = "api";
        AppProperties.Rule rule = config.defaultRule();
        if (post && path.equals("/api/v1/auth/login")) {
            bucket = "login";
            rule = config.login();
        } else if (post && path.equals("/api/v1/auth/login/mfa")) {
            bucket = "mfa";
            rule = config.mfa();
        } else if (post && path.equals("/api/v1/auth/register")) {
            bucket = "register";
            rule = config.register();
        } else if (post && (path.equals("/api/v1/auth/forgot-password")
                || path.equals("/api/v1/auth/reset-password")
                || path.equals("/api/v1/auth/resend-verification"))) {
            bucket = "forgot";
            rule = config.forgotPassword();
        } else if (post && path.equals("/api/v1/auth/refresh")) {
            bucket = "refresh";
            rule = config.refresh();
        }
        try {
            limiter.check(bucket, ClientInfo.ip(request), rule);
        } catch (ApiException e) {
            response.setHeader("Retry-After", String.valueOf(e.getRetryAfterSeconds()));
            ErrorResponses.write(response, mapper, HttpStatus.TOO_MANY_REQUESTS, e.getCode(), e.getMessage());
            return;
        }
        chain.doFilter(request, response);
    }
}
