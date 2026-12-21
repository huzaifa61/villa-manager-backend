package com.villamanager.service;

import com.villamanager.entity.User;
import com.villamanager.exception.AuthenticationFailedException;
import com.villamanager.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

@Service
public class CurrentUserService {

    @Autowired
    private UserRepository userRepository;

    public User getCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || authentication.getPrincipal() == null) {
            throw new AuthenticationFailedException("Authentication is required");
        }
        Long userId = Long.valueOf(String.valueOf(authentication.getPrincipal()));
        User user = userRepository.findById(userId)
                .filter(u -> Boolean.TRUE.equals(u.getIsActive()))
                .orElseThrow(() -> new AuthenticationFailedException("Account is unavailable"));
        if (user.getSubscriptionExpiresAt() != null && user.getSubscriptionExpiresAt().isBefore(java.time.LocalDateTime.now()))
            throw new AuthenticationFailedException("Your subscription has expired");
        if (user.getRole() == com.villamanager.entity.UserRole.VIEWER && user.getVillaId() != null
                && userRepository.findByVillaIdAndRole(user.getVillaId(), com.villamanager.entity.UserRole.VILLA_MANAGER).stream()
                    .anyMatch(manager -> manager.getSubscriptionExpiresAt() != null && manager.getSubscriptionExpiresAt().isBefore(java.time.LocalDateTime.now())))
            throw new AuthenticationFailedException("The property subscription has expired");
        return user;
    }
}
