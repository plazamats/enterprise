package com.enterprise.iam.controller;

import com.enterprise.iam.dto.UserDtos.MeResponse;
import com.enterprise.iam.dto.UserDtos.UpdateProfileRequest;
import com.enterprise.iam.security.IamUserPrincipal;
import com.enterprise.iam.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me")
@Tag(name = "Profile")
public class ProfileController {

    private final UserService userService;

    public ProfileController(UserService userService) {
        this.userService = userService;
    }

    @Operation(summary = "The signed-in user with roles, permissions and organization settings")
    @GetMapping
    public MeResponse me(@AuthenticationPrincipal IamUserPrincipal actor) {
        return userService.me(actor);
    }

    @Operation(summary = "Update your own name")
    @PatchMapping
    public MeResponse update(@AuthenticationPrincipal IamUserPrincipal actor,
                             @Valid @RequestBody UpdateProfileRequest request) {
        return userService.updateProfile(actor, request);
    }
}
