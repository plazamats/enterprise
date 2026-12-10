package com.enterprise.iam.security;

import com.enterprise.iam.config.AppProperties;
import com.enterprise.iam.exception.ApiException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;





@Component
public class AuthCookies {

    public static final String AUTH_PATH = "/api/v1/auth";
    public static final String MFA_COOKIE = "iam_mfa";
    private static final String MFA_PATH = "/api/v1/auth/login/mfa";

    private final AppProperties.Refresh refresh;
    private final Duration mfaTtl;

    public AuthCookies(AppProperties properties) {
        this.refresh = properties.refresh();
        this.mfaTtl = properties.jwt().mfaTtl();
    }

    public ResponseCookie refreshCookie(String rawToken, Duration maxAge) {
        return build(refresh.cookieName(), rawToken, AUTH_PATH, maxAge);
    }

    public ResponseCookie clearRefreshCookie() {
        return build(refresh.cookieName(), "", AUTH_PATH, Duration.ZERO);
    }

    public ResponseCookie mfaCookie(String token) {
        return build(MFA_COOKIE, token, MFA_PATH, mfaTtl);
    }

    public ResponseCookie clearMfaCookie() {
        return build(MFA_COOKIE, "", MFA_PATH, Duration.ZERO);
    }

    public String readRefreshToken(HttpServletRequest request) {
        return read(request, refresh.cookieName());
    }

    public String readMfaChallenge(HttpServletRequest request) {
        return read(request, MFA_COOKIE);
    }





    public void requireCsrfHeader(HttpServletRequest request) {
        if (!"XMLHttpRequest".equals(request.getHeader("X-Requested-With"))) {
            throw ApiException.forbidden("CSRF_HEADER_MISSING", "Missing required request header");
        }
    }

    private ResponseCookie build(String name, String value, String path, Duration maxAge) {
        return ResponseCookie.from(name, value)
                .httpOnly(true)
                .secure(refresh.secureCookie())
                .sameSite(refresh.sameSite())
                .path(path)
                .maxAge(maxAge)
                .build();
    }

    private String read(HttpServletRequest request, String name) {
        if (request.getCookies() == null) {
            return null;
        }
        for (Cookie cookie : request.getCookies()) {
            if (name.equals(cookie.getName()) && !cookie.getValue().isBlank()) {
                return cookie.getValue();
            }
        }
        return null;
    }
}
