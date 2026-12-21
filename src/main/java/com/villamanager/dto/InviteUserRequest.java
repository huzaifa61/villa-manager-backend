package com.villamanager.dto;

import com.villamanager.entity.UserRole;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.LocalDateTime;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class InviteUserRequest {
    @Email(message = "Enter a valid email address")
    @Size(max = 254)
    private String email;
    private String fullName;
    private String phoneNumber;
    private UserRole role;
    private Long villaId;
    private LocalDateTime subscriptionExpiresAt;
    private Integer maxViewers;
}
