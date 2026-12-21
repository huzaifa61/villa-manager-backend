package com.villamanager.entity;

import jakarta.persistence.*;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "bookings")
@Data
public class Booking {
    public enum Status { PENDING, CONFIRMED, CHECKED_IN, CHECKED_OUT, CANCELLED }
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false) private Long villaId;
    @Column(nullable = false) private Long apartmentId;
    @Column(nullable = false) private Long guestId;
    @Column(nullable = false) private LocalDate checkIn;
    @Column(nullable = false) private LocalDate checkOut;
    @Enumerated(EnumType.STRING) @Column(nullable = false)
    private Status status = Status.CONFIRMED;
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal total;
    @Column(length = 4000) private String notes;
    private LocalDateTime createdAt = LocalDateTime.now();
}
