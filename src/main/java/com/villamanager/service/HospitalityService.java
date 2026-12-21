package com.villamanager.service;

import com.villamanager.dto.HospitalityRequests.*;
import com.villamanager.entity.*;
import com.villamanager.exception.InvalidOperationException;
import com.villamanager.exception.ResourceNotFoundException;
import com.villamanager.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
@Transactional
public class HospitalityService {
    private final AccessControlService access;
    private final VillaRepository villas;
    private final ApartmentRepository apartments;
    private final GuestRepository guests;
    private final BookingRepository bookings;
    private final DocumentRecordRepository documents;
    private final PaymentRepository payments;

    private void read(Long villaId) {
        access.requireVillaRead(villaId);
        if (!villas.existsById(villaId)) throw new ResourceNotFoundException("Property not found");
    }

    public List<Guest> guests(Long villaId) { read(villaId); return guests.findByVillaId(villaId); }
    public List<Booking> bookings(Long villaId) { read(villaId); return bookings.findByVillaId(villaId); }
    public List<DocumentRecord> documents(Long villaId) { read(villaId); return documents.findByVillaId(villaId); }

    public Guest saveGuest(Long villaId, Long id, GuestRequest body) {
        read(villaId);
        access.requireVillaManage(villaId);
        Guest guest = id == null ? new Guest() : guests.findById(id)
            .filter(g -> g.getVillaId().equals(villaId))
            .orElseThrow(() -> new ResourceNotFoundException("Guest not found"));
        String email = body.email().trim().toLowerCase(java.util.Locale.ROOT);
        if (guests.existsByVillaIdAndEmailIgnoreCaseAndIdNot(villaId, email, id == null ? -1L : id))
            throw new InvalidOperationException("A guest with this email already exists at this property");
        guest.setVillaId(villaId);
        guest.setName(body.name().trim()); guest.setEmail(email);
        guest.setPhone(body.phone()); guest.setCountry(body.country()); guest.setNotes(body.notes());
        return guests.save(guest);
    }

    public void deleteGuest(Long villaId, Long id) {
        read(villaId); access.requireVillaManage(villaId);
        Guest guest = guests.findById(id).filter(g -> g.getVillaId().equals(villaId))
            .orElseThrow(() -> new ResourceNotFoundException("Guest not found"));
        if (bookings.existsByGuestId(id)) throw new InvalidOperationException("Remove this guest's reservations first");
        guests.delete(guest);
    }

    public Booking saveBooking(Long villaId, Long id, BookingRequest body) {
        read(villaId); access.requireVillaManage(villaId);
        // Serialize reservations for a unit, including on separate server instances.
        Apartment unit = apartments.findLockedById(body.apartmentId())
            .filter(a -> a.getVillaId().equals(villaId))
            .orElseThrow(() -> new ResourceNotFoundException("Unit not found at this property"));
        Booking booking = id == null ? new Booking() : bookings.findById(id)
            .filter(b -> b.getVillaId().equals(villaId))
            .orElseThrow(() -> new ResourceNotFoundException("Reservation not found"));
        guests.findById(body.guestId()).filter(g -> g.getVillaId().equals(villaId))
            .orElseThrow(() -> new ResourceNotFoundException("Guest not found at this property"));
        if (!body.checkOut().isAfter(body.checkIn()))
            throw new InvalidOperationException("Check-out must be after check-in");
        boolean active = body.status() != Booking.Status.CANCELLED && body.status() != Booking.Status.CHECKED_OUT;
        if (active && (unit.getStatus() == ApartmentStatus.MAINTENANCE || unit.getStatus() == ApartmentStatus.UNDER_MAINTENANCE))
            throw new InvalidOperationException("This unit is under maintenance");
        if (active && bookings.findByApartmentId(unit.getId()).stream().anyMatch(b ->
            !Objects.equals(b.getId(), id) && b.getStatus() != Booking.Status.CANCELLED && b.getStatus() != Booking.Status.CHECKED_OUT
            && body.checkIn().isBefore(b.getCheckOut()) && body.checkOut().isAfter(b.getCheckIn())))
            throw new InvalidOperationException("This unit already has a reservation for those dates");
        if (id != null && payments.existsByBookingId(id) && !Objects.equals(booking.getApartmentId(), body.apartmentId()))
            throw new InvalidOperationException("Remove linked payments before changing the reservation's unit");
        java.math.BigDecimal collected = id == null ? java.math.BigDecimal.ZERO : payments.findByBookingId(id).stream()
            .filter(p -> p.getStatus() == PaymentStatus.COMPLETED || p.getStatus() == PaymentStatus.PAID)
            .map(Payment::getAmount).reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add);
        if (body.total().compareTo(collected) < 0) throw new InvalidOperationException("Total cannot be less than collected payments");
        booking.setVillaId(villaId); booking.setApartmentId(body.apartmentId()); booking.setGuestId(body.guestId());
        booking.setCheckIn(body.checkIn()); booking.setCheckOut(body.checkOut()); booking.setStatus(body.status());
        booking.setTotal(body.total()); booking.setNotes(body.notes());
        return bookings.save(booking);
    }

    public void deleteBooking(Long villaId, Long id) {
        read(villaId); access.requireVillaManage(villaId);
        Booking booking = bookings.findById(id).filter(b -> b.getVillaId().equals(villaId))
            .orElseThrow(() -> new ResourceNotFoundException("Reservation not found"));
        if (payments.existsByBookingId(id)) throw new InvalidOperationException("Remove linked payments before deleting this reservation");
        bookings.delete(booking);
    }

    public DocumentRecord saveDocument(Long villaId, Long id, DocumentRequest body) {
        read(villaId); access.requireVillaManage(villaId);
        if (body.link() != null && !body.link().isBlank()) {
            java.net.URI uri;
            try { uri = java.net.URI.create(body.link()); } catch (IllegalArgumentException e) {
                throw new InvalidOperationException("Use an http or https document link");
            }
            if (!("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme())) || uri.getHost() == null)
                throw new InvalidOperationException("Use an http or https document link");
        }
        DocumentRecord doc = id == null ? new DocumentRecord() : documents.findById(id)
            .filter(d -> d.getVillaId().equals(villaId))
            .orElseThrow(() -> new ResourceNotFoundException("Document not found"));
        doc.setVillaId(villaId); doc.setTitle(body.title().trim()); doc.setType(body.type());
        doc.setLink(body.link()); doc.setRenewalDate(body.renewalDate()); doc.setNotes(body.notes());
        doc.setUpdatedAt(LocalDateTime.now());
        return documents.save(doc);
    }

    public void deleteDocument(Long villaId, Long id) {
        read(villaId); access.requireVillaManage(villaId);
        DocumentRecord doc = documents.findById(id).filter(d -> d.getVillaId().equals(villaId))
            .orElseThrow(() -> new ResourceNotFoundException("Document not found"));
        documents.delete(doc);
    }
}
