package com.villamanager.repository;

import com.villamanager.entity.Guest;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface GuestRepository extends JpaRepository<Guest, Long> {
    List<Guest> findByVillaId(Long villaId);
    boolean existsByVillaIdAndEmailIgnoreCaseAndIdNot(Long villaId, String email, Long id);
    void deleteByVillaId(Long villaId);
}
