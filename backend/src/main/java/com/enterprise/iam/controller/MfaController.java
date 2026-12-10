package com.enterprise.iam.controller;

import com.enterprise.iam.dto.MfaDtos.CodeRequest;
import com.enterprise.iam.dto.MfaDtos.DisableRequest;
import com.enterprise.iam.dto.MfaDtos.SetupResponse;
import com.enterprise.iam.dto.MfaDtos.StatusResponse;
import com.enterprise.iam.security.IamUserPrincipal;
import com.enterprise.iam.service.MfaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/mfa")
@Tag(name = "Multi-factor authentication")
public class MfaController {

    private final MfaService mfaService;

    public MfaController(MfaService mfaService) {
        this.mfaService = mfaService;
    }

    @Operation(summary = "Whether MFA is enabled for the signed-in user")
    @GetMapping("/status")
    public StatusResponse status(@AuthenticationPrincipal IamUserPrincipal actor) {
        return new StatusResponse(mfaService.isEnabled(actor.getUserId()));
    }

    @Operation(summary = "Start enrollment: returns the shared secret and an otpauth URI for a QR code")
    @PostMapping("/setup")
    public SetupResponse setup(@AuthenticationPrincipal IamUserPrincipal actor) {
        return mfaService.setup(actor);
    }

    @Operation(summary = "Finish enrollment by proving the authenticator app works")
    @PostMapping("/enable")
    public ResponseEntity<Void> enable(@AuthenticationPrincipal IamUserPrincipal actor,
                                       @Valid @RequestBody CodeRequest request) {
        mfaService.enable(actor, request.code());
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Turn MFA off; requires the password and a current code")
    @PostMapping("/disable")
    public ResponseEntity<Void> disable(@AuthenticationPrincipal IamUserPrincipal actor,
                                        @Valid @RequestBody DisableRequest request) {
        mfaService.disable(actor, request.password(), request.code());
        return ResponseEntity.noContent().build();
    }
}
