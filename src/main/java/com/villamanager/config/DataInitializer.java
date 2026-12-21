package com.villamanager.config;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import com.villamanager.entity.*;
import com.villamanager.repository.*;
import java.time.LocalDateTime;

@Component
public class DataInitializer implements CommandLineRunner {

    @Autowired private VillaRepository villaRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PaymentCategoryRepository paymentCategoryRepository;
    @Autowired private ExpenseCategoryRepository expenseCategoryRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    @Override
    public void run(String... args) {
        seedUsers();
        seedCategories();
    }

    private void seedVilla() {
        if (villaRepository.count() == 0) {
            Villa villa = new Villa();
            villa.setName("VillaSphere");
            villa.setLocation("Cairo, Egypt");
            villa.setDescription("Main managed villa");
            villa.setTotalApartments(0);
            villa.setIsActive(true);
            villa.setCreatedAt(LocalDateTime.now());
            villa.setUpdatedAt(LocalDateTime.now());
            villaRepository.save(villa);
            System.out.println("✅ Default villa created with ID: " + villa.getId());
        }
    }

    @org.springframework.beans.factory.annotation.Value("${app.bootstrap.email:}") private String adminEmail;
    @org.springframework.beans.factory.annotation.Value("${app.bootstrap.password:}") private String adminPassword;

    private void seedUsers() {
        if (adminEmail.isBlank()) return;
        if (userRepository.existsByEmailIgnoreCase(adminEmail.trim())) return;
        if (adminPassword.length() < 12) throw new IllegalStateException("Bootstrap admin password must be at least 12 characters");
        if (userRepository.count() > 0) throw new IllegalStateException("Bootstrap is only allowed for an empty user database");
        User admin = new User();
        admin.setEmail(adminEmail.trim().toLowerCase(java.util.Locale.ROOT));
        admin.setFullName("Administrator");
        admin.setPassword(passwordEncoder.encode(adminPassword));
        admin.setRole(UserRole.GENERAL_MANAGER);
        admin.setIsActive(true);
        userRepository.save(admin);
    }

    private void seedCategories() {
        if (paymentCategoryRepository.count() == 0) {
            String[] paymentCats = {"Rent", "Maintenance Fee", "Utility", "Parking", "Other"};
            for (String name : paymentCats) {
                PaymentCategory cat = new PaymentCategory();
                cat.setName(name);
                cat.setIsActive(true);
                paymentCategoryRepository.save(cat);
            }
            System.out.println("✅ Payment categories seeded");
        }
        if (expenseCategoryRepository.count() == 0) {
            String[] expenseCats = {"Maintenance", "Utilities", "Cleaning", "Security", "Management", "Other"};
            for (String name : expenseCats) {
                ExpenseCategory cat = new ExpenseCategory();
                cat.setName(name);
                cat.setIsActive(true);
                expenseCategoryRepository.save(cat);
            }
            System.out.println("✅ Expense categories seeded");
        }
    }
}
