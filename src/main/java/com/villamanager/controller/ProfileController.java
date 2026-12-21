package com.villamanager.controller;

import com.villamanager.dto.ApiResponse;
import com.villamanager.dto.UserDto;
import com.villamanager.entity.User;
import com.villamanager.repository.UserRepository;
import com.villamanager.service.AccessControlService;
import com.villamanager.service.UserManagementService;
import com.villamanager.exception.InvalidOperationException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/v1/users/me")
@RequiredArgsConstructor
public class ProfileController {
    private final AccessControlService access;
    private final UserRepository repository;
    private final UserManagementService users;
    public record Profile(@NotBlank @Size(max=255) String fullName, @NotBlank @Email @Size(max=255) String email) {}
    @PutMapping public ApiResponse<UserDto> update(@Valid @RequestBody Profile profile) {
        User user = access.currentUser();
        String email = profile.email().trim().toLowerCase(java.util.Locale.ROOT);
        repository.findByEmailIgnoreCase(email).filter(existing -> !existing.getId().equals(user.getId())).ifPresent(existing -> {
            throw new InvalidOperationException("This email is already in use");
        });
        user.setFullName(profile.fullName().trim()); user.setEmail(email);
        return ApiResponse.success("Profile updated", users.mapToDto(repository.save(user)));
    }
}
