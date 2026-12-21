package com.villamanager.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import com.villamanager.dto.ApiResponse;
import com.villamanager.dto.AcceptInviteRequest;
import com.villamanager.dto.AuthResponse;
import com.villamanager.dto.LoginRequest;
import com.villamanager.dto.RegisterRequest;
import com.villamanager.service.AuthenticationService;

@RestController
@RequestMapping("/v1/auth")
public class AuthController {

    @Autowired
    private AuthenticationService authenticationService;

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthResponse>> login(@RequestBody LoginRequest request) {
        AuthResponse response = authenticationService.login(request);
        return ResponseEntity.ok(ApiResponse.success("Login successful", response));
    }

    @PostMapping("/accept-invite")
    public ResponseEntity<ApiResponse<AuthResponse>> acceptInvite(@RequestBody AcceptInviteRequest request) {
        AuthResponse response = authenticationService.acceptInvite(request);
        return ResponseEntity.ok(ApiResponse.success("Invitation accepted successfully", response));
    }

    @Autowired private com.villamanager.service.AccessControlService access;
    @Autowired private com.villamanager.service.UserManagementService users;
    @GetMapping("/me")
    public ApiResponse<com.villamanager.dto.UserDto> me() {
        return ApiResponse.success("Current user", users.mapToDto(access.currentUser()));
    }

    @GetMapping("/validate")
    public ResponseEntity<ApiResponse<String>> validateToken() {
        access.currentUser();
        return ResponseEntity.ok(ApiResponse.success("Token is valid", "OK"));
    }
}
