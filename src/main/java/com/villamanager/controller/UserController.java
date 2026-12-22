package com.villamanager.controller;

import com.villamanager.dto.ApiResponse;
import com.villamanager.dto.InviteUserRequest;
import com.villamanager.dto.UserDto;
import com.villamanager.entity.User;
import com.villamanager.entity.UserRole;
import com.villamanager.exception.ResourceNotFoundException;
import com.villamanager.repository.UserRepository;
import com.villamanager.service.AccessControlService;
import com.villamanager.service.UserManagementService;
import com.villamanager.service.EmailService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import jakarta.validation.Valid;

@Slf4j
@RestController
@RequestMapping("/v1/users")
public class UserController {

    @Autowired private UserManagementService userManagementService;
    @Autowired private AccessControlService accessControlService;
    @Autowired private UserRepository userRepository;
    @Autowired private EmailService emailService;

    @PostMapping("/email/test-connection")
    public ResponseEntity<ApiResponse<EmailService.ConnectionCheck>> testEmailConnection() {
        accessControlService.requireGeneralManager();
        return ResponseEntity.ok(ApiResponse.success("SMTP connection checked", emailService.checkSmtpConnection()));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<UserDto>>> listUsers() {
        return ResponseEntity.ok(ApiResponse.success("Users retrieved successfully", userManagementService.listUsers()));
    }

    @PostMapping("/invite")
    public ResponseEntity<ApiResponse<UserDto>> inviteUser(@Valid @RequestBody InviteUserRequest request) {
        UserDto user = userManagementService.inviteUser(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Invitation created", user));
    }

    @PostMapping("/{userId}/resend-invite")
    public ResponseEntity<ApiResponse<UserDto>> resendInvitation(@PathVariable Long userId) {
        return ResponseEntity.ok(ApiResponse.success("Invitation renewed", userManagementService.resendInvitation(userId)));
    }

    @PutMapping("/{userId}")
    public ResponseEntity<ApiResponse<UserDto>> updateUser(@PathVariable Long userId, @RequestBody InviteUserRequest request) {
        return ResponseEntity.ok(ApiResponse.success("User updated successfully", userManagementService.updateUser(userId, request)));
    }

    @DeleteMapping("/{userId}")
    public ResponseEntity<ApiResponse<Void>> deleteUser(@PathVariable Long userId) {
        userManagementService.deleteUser(userId);
        return ResponseEntity.ok(ApiResponse.success("User deleted successfully", null));
    }

    @PostMapping("/push-token")
    public ResponseEntity<ApiResponse<Void>> savePushToken(@RequestBody Map<String, String> body) {
        User user = accessControlService.currentUser();
        String token = body.get("token");
        if (token != null && !token.isBlank()) {
            user.setPushToken(token);
            userRepository.save(user);
        }
        return ResponseEntity.ok(ApiResponse.success("Push token saved", null));
    }

    // ── Subscription Management (General Manager only) ────────────────────────

    @PutMapping("/{userId}/subscription")
    public ResponseEntity<ApiResponse<UserDto>> updateSubscription(
            @PathVariable Long userId,
            @RequestBody Map<String, Object> body) {
        accessControlService.requireGeneralManager();
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (user.getRole() != UserRole.VILLA_MANAGER) {
            throw new com.villamanager.exception.InvalidOperationException("Subscription can only be set for Villa Managers");
        }
        if (body.containsKey("subscriptionExpiresAt")) {
            Object val = body.get("subscriptionExpiresAt");
            user.setSubscriptionExpiresAt(val != null && !val.toString().isBlank()
                ? LocalDateTime.parse(val.toString())
                : null);
        }
        if (body.containsKey("maxViewers") && body.get("maxViewers") != null) {
            try {
                int maxViewers = Integer.parseInt(body.get("maxViewers").toString());
                if (maxViewers < 0) maxViewers = 0;
                user.setMaxViewers(maxViewers);
            } catch (NumberFormatException ignored) {}
        }
        User saved = userRepository.save(user);
        log.info("Subscription updated for user {}: maxViewers={}, expiresAt={}",
                saved.getId(), saved.getMaxViewers(), saved.getSubscriptionExpiresAt());
        return ResponseEntity.ok(ApiResponse.success("Subscription updated successfully", userManagementService.mapToDto(saved)));
    }

    @DeleteMapping("/{userId}/subscription")
    public ResponseEntity<ApiResponse<UserDto>> revokeSubscription(@PathVariable Long userId) {
        accessControlService.requireGeneralManager();
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        user.setSubscriptionExpiresAt(LocalDateTime.now().minusSeconds(1)); // expire immediately
        User saved = userRepository.save(user);
        return ResponseEntity.ok(ApiResponse.success("Subscription revoked", userManagementService.mapToDto(saved)));
    }
}
