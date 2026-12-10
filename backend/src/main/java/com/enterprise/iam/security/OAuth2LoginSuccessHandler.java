package com.enterprise.iam.security;

import com.enterprise.iam.config.AppProperties;
import com.enterprise.iam.exception.ApiException;
import com.enterprise.iam.service.OAuthLoginService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;





@Component
public class OAuth2LoginSuccessHandler implements AuthenticationSuccessHandler {

    private final OAuthLoginService loginService;
    private final AuthCookies cookies;
    private final AppProperties properties;

    public OAuth2LoginSuccessHandler(OAuthLoginService loginService, AuthCookies cookies, AppProperties properties) {
        this.loginService = loginService;
        this.cookies = cookies;
        this.properties = properties;
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws IOException {
        String base = properties.frontendUrl().replaceAll("/+$", "");
        String target;
        try {
            OAuthLoginService.Outcome outcome = loginService.handle((OAuth2User) authentication.getPrincipal());
            if (outcome.mfaChallenge() != null) {
                response.addHeader(HttpHeaders.SET_COOKIE, cookies.mfaCookie(outcome.mfaChallenge()).toString());
                target = "/login/mfa?via=oauth";
            } else {
                response.addHeader(HttpHeaders.SET_COOKIE,
                        cookies.refreshCookie(outcome.session().refreshToken(), outcome.session().refreshTtl()).toString());
                target = "/oauth2/callback";
            }
        } catch (ApiException e) {
            target = "/login?error=" + URLEncoder.encode(e.getCode().toLowerCase(), StandardCharsets.UTF_8);
        }
        SecurityContextHolder.clearContext();
        response.sendRedirect(base + target);
    }
}
