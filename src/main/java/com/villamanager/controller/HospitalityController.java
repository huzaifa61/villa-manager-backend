package com.villamanager.controller;

import com.villamanager.dto.ApiResponse;
import com.villamanager.dto.HospitalityRequests.*;
import com.villamanager.entity.*;
import com.villamanager.service.HospitalityService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/v1/villas/{villaId}")
@RequiredArgsConstructor
public class HospitalityController {
    private final HospitalityService service;
    @GetMapping("/guests") public ApiResponse<List<Guest>> guests(@PathVariable Long villaId) {
        return ApiResponse.success("Guests retrieved", service.guests(villaId));
    }
    @PostMapping("/guests") public ApiResponse<Guest> createGuest(@PathVariable Long villaId, @Valid @RequestBody GuestRequest body) {
        return ApiResponse.success("Guest created", service.saveGuest(villaId, null, body));
    }
    @PutMapping("/guests/{id}") public ApiResponse<Guest> updateGuest(@PathVariable Long villaId, @PathVariable Long id, @Valid @RequestBody GuestRequest body) {
        return ApiResponse.success("Guest updated", service.saveGuest(villaId, id, body));
    }
    @DeleteMapping("/guests/{id}") public ApiResponse<Void> deleteGuest(@PathVariable Long villaId, @PathVariable Long id) {
        service.deleteGuest(villaId, id); return ApiResponse.success("Guest deleted", null);
    }
    @GetMapping("/bookings") public ApiResponse<List<Booking>> bookings(@PathVariable Long villaId) {
        return ApiResponse.success("Reservations retrieved", service.bookings(villaId));
    }
    @PostMapping("/bookings") public ApiResponse<Booking> createBooking(@PathVariable Long villaId, @Valid @RequestBody BookingRequest body) {
        return ApiResponse.success("Reservation created", service.saveBooking(villaId, null, body));
    }
    @PutMapping("/bookings/{id}") public ApiResponse<Booking> updateBooking(@PathVariable Long villaId, @PathVariable Long id, @Valid @RequestBody BookingRequest body) {
        return ApiResponse.success("Reservation updated", service.saveBooking(villaId, id, body));
    }
    @DeleteMapping("/bookings/{id}") public ApiResponse<Void> deleteBooking(@PathVariable Long villaId, @PathVariable Long id) {
        service.deleteBooking(villaId, id); return ApiResponse.success("Reservation deleted", null);
    }
    @GetMapping("/documents") public ApiResponse<List<DocumentRecord>> documents(@PathVariable Long villaId) {
        return ApiResponse.success("Documents retrieved", service.documents(villaId));
    }
    @PostMapping("/documents") public ApiResponse<DocumentRecord> createDocument(@PathVariable Long villaId, @Valid @RequestBody DocumentRequest body) {
        return ApiResponse.success("Document created", service.saveDocument(villaId, null, body));
    }
    @PutMapping("/documents/{id}") public ApiResponse<DocumentRecord> updateDocument(@PathVariable Long villaId, @PathVariable Long id, @Valid @RequestBody DocumentRequest body) {
        return ApiResponse.success("Document updated", service.saveDocument(villaId, id, body));
    }
    @DeleteMapping("/documents/{id}") public ApiResponse<Void> deleteDocument(@PathVariable Long villaId, @PathVariable Long id) {
        service.deleteDocument(villaId, id); return ApiResponse.success("Document deleted", null);
    }
}
