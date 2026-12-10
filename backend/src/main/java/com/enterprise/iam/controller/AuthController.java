package com.enterprise.iam.controller;

import com.enterprise.iam.config.AppProperties;
import com.enterprise.iam.dto.AuthDtos.ChangePasswordRequest;
import com.enterprise.iam.dto.AuthDtos.EmailRequest;
import com.enterprise.iam.dto.AuthDtos.LoginRequest;
import com.enterprise.iam.dto.AuthDtos.LoginResponse;
import com.enterprise.iam.dto.AuthDtos.MessageResponse;
import com.enterprise.iam.dto.AuthDtos.MfaLoginRequest;
import com.enterprise.iam.dto.AuthDtos.ProvidersResponse;
import com.enterprise.iam.dto.AuthDtos.RegisterRequest;
import com.enterprise.iam.dto.AuthDtos.ResetPasswordRequest;
import com.enterprise.iam.dto.AuthDtos.SessionDto;
import com.enterprise.iam.dto.AuthDtos.TokenRequest;
import com.enterprise.iam.security.AuthCookies;
import com.enterprise.iam.security.IamUserPrincipal;
import com.enterprise.iam.service.AccountService;
import com.enterprise.iam.service.AuthService;
import com.enterprise.iam.service.RefreshTokenService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentication")
public class AuthController {

    private final AuthService authService;
    private final AccountService accountService;
    private final RefreshTokenService refreshTokens;
    private final AuthCookies cookies;
    private final AppProperties properties;

    public AuthController(AuthService authService, AccountService accountService, RefreshTokenService refreshTokens,
                          AuthCookies cookies, AppProperties properties) {
        this.authService = authService;
        this.accountService = accountService;
        this.refreshTokens = refreshTokens;
        this.cookies = cookies;
        this.properties = properties;
    }

    @Operation(summary = "Create an organization and its first administrator; sends a verification email")
    @PostMapping("/register")
    public ResponseEntity<MessageResponse> register(@Valid @RequestBody RegisterRequest request) {
        accountService.register(request);
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(new MessageResponse("If the address can be used, a verification email is on its way."));
    }

    @Operation(summary = "Confirm an email address with the token from the verification email")
    @PostMapping("/verify-email")
    public MessageResponse verifyEmail(@Valid @RequestBody TokenRequest request) {
        accountService.verifyEmail(request.token());
        return new MessageResponse("Email address verified. You can sign in now.");
    }

    @Operation(summary = "Send the verification email again")
    @PostMapping("/resend-verification")
    public ResponseEntity<MessageResponse> resendVerification(@Valid @RequestBody EmailRequest request) {
        accountService.resendVerification(request.email());
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(new MessageResponse("If the account needs verification, a new email is on its way."));
    }

    @Operation(summary = "Sign in with email and password. Returns tokens, or an MFA challenge when MFA is enabled")
    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return respond(authService.login(request));
    }

    @Operation(summary = "Finish sign-in with a TOTP code")
    @PostMapping("/login/mfa")
    public ResponseEntity<LoginResponse> loginWithMfa(@Valid @RequestBody MfaLoginRequest request,
                                                      HttpServletRequest http) {
        String challenge = request.mfaToken();
        if (challenge == null || challenge.isBlank()) {
            cookies.requireCsrfHeader(http);
            challenge = cookies.readMfaChallenge(http);
        }
        AuthService.AuthResult result = authService.loginWithMfa(challenge, request.code());
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE,
                        cookies.refreshCookie(result.refreshToken(), result.refreshTtl()).toString())
                .header(HttpHeaders.SET_COOKIE, cookies.clearMfaCookie().toString())
                .body(result.body());
    }

    @Operation(summary = "Exchange the refresh cookie for a new access token and a rotated refresh cookie")
    @PostMapping("/refresh")
    public ResponseEntity<LoginResponse> refresh(HttpServletRequest http) {
        cookies.requireCsrfHeader(http);
        return respond(authService.refresh(cookies.readRefreshToken(http)));
    }

    @Operation(summary = "End the current session")
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest http, @AuthenticationPrincipal IamUserPrincipal principal) {
        cookies.requireCsrfHeader(http);
        authService.logout(cookies.readRefreshToken(http), principal);
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cookies.clearRefreshCookie().toString())
                .build();
    }

    @Operation(summary = "End every session of the current user")
    @PostMapping("/logout-all")
    public ResponseEntity<Void> logoutAll(@AuthenticationPrincipal IamUserPrincipal principal) {
        authService.logoutEverywhere(principal);
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cookies.clearRefreshCookie().toString())
                .build();
    }

    @Operation(summary = "Request a password reset email")
    @PostMapping("/forgot-password")
    public ResponseEntity<MessageResponse> forgotPassword(@Valid @RequestBody EmailRequest request) {
        accountService.forgotPassword(request.email());
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(new MessageResponse("If the address belongs to an account, a reset email is on its way."));
    }

    @Operation(summary = "Choose a new password with the token from the reset or invitation email")
    @PostMapping("/reset-password")
    public MessageResponse resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        accountService.resetPassword(request.token(), request.newPassword());
        return new MessageResponse("Password updated. You can sign in now.");
    }

    @Operation(summary = "Change the password of the signed-in user and end their other sessions")
    @PostMapping("/change-password")
    public ResponseEntity<Void> changePassword(@AuthenticationPrincipal IamUserPrincipal actor,
                                               @Valid @RequestBody ChangePasswordRequest request) {
        accountService.changePassword(actor, request);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "List the active sessions of the signed-in user")
    @GetMapping("/sessions")
    public List<SessionDto> sessions(@AuthenticationPrincipal IamUserPrincipal actor) {
        return refreshTokens.sessions(actor.getUserId(), actor.getSessionId());
    }

    @Operation(summary = "Revoke one of the signed-in user's own sessions")
    @DeleteMapping("/sessions/{sessionId}")
    public ResponseEntity<Void> revokeSession(@AuthenticationPrincipal IamUserPrincipal actor,
                                              @PathVariable UUID sessionId) {
        refreshTokens.revokeOwnSession(actor.getUserId(), sessionId);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Which external sign-in providers are enabled")
    @GetMapping("/providers")
    public ProvidersResponse providers() {
        return new ProvidersResponse(properties.oauth2().google().enabled());
    }

    private ResponseEntity<LoginResponse> respond(AuthService.AuthResult result) {
        ResponseEntity.BodyBuilder builder = ResponseEntity.ok();
        if (result.refreshToken() != null) {
            builder.header(HttpHeaders.SET_COOKIE,
                    cookies.refreshCookie(result.refreshToken(), result.refreshTtl()).toString());
        }
        return builder.body(result.body());
    }
}
