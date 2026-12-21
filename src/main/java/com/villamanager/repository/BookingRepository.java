package com.villamanager.repository;

import com.villamanager.entity.Booking;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface BookingRepository extends JpaRepository<Booking, Long> {
    List<Booking> findByVillaId(Long villaId);
    List<Booking> findByApartmentId(Long apartmentId);
    boolean existsByGuestId(Long guestId);
    boolean existsByApartmentId(Long apartmentId);
    void deleteByVillaId(Long villaId);
}
