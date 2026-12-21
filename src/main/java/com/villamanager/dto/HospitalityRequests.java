package com.villamanager.dto;

import com.villamanager.entity.Booking;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;

public final class HospitalityRequests {
    public record GuestRequest(
        @NotBlank @Size(max = 255) String name,
        @NotBlank @Email @Size(max = 255) String email,
        @Size(max = 255) String phone,
        @Size(max = 255) String country,
        @Size(max = 4000) String notes) {}

    public record BookingRequest(
        @NotNull @Positive Long apartmentId,
        @NotNull @Positive Long guestId,
        @NotNull LocalDate checkIn,
        @NotNull LocalDate checkOut,
        @NotNull Booking.Status status,
        @NotNull @DecimalMin("0.01") @Digits(integer = 8, fraction = 2) BigDecimal total,
        @Size(max = 4000) String notes) {}

    public record DocumentRequest(
        @NotBlank @Size(max = 255) String title,
        @Size(max = 255) String type,
        @Size(max = 2000) String link,
        LocalDate renewalDate,
        @Size(max = 4000) String notes) {}
}
