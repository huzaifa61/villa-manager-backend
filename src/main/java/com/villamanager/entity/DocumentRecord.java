package com.villamanager.entity;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "documents")
@Data
public class DocumentRecord {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false) private Long villaId;
    @Column(nullable = false) private String title;
    private String type;
    @Column(length = 2000) private String link;
    private LocalDate renewalDate;
    @Column(length = 4000) private String notes;
    private LocalDateTime updatedAt = LocalDateTime.now();
}
