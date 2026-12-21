package com.villamanager.entity;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDateTime;

@Entity
@Table(name = "guests")
@Data
public class Guest {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false) private Long villaId;
    @Column(nullable = false) private String name;
    @Column(nullable = false) private String email;
    private String phone;
    private String country;
    @Column(length = 4000) private String notes;
    private LocalDateTime createdAt = LocalDateTime.now();
}
