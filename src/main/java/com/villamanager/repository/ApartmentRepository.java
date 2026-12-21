package com.villamanager.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import com.villamanager.entity.Apartment;
import java.util.List;

@Repository
public interface ApartmentRepository extends JpaRepository<Apartment, Long> {
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select a from Apartment a where a.id = :id")
    java.util.Optional<Apartment> findLockedById(@org.springframework.data.repository.query.Param("id") Long id);
    List<Apartment> findByVillaId(Long villaId);
    long countByVillaId(Long villaId);
    void deleteByVillaId(Long villaId);
    Long countByVillaIdAndStatusOrderByCreatedAtDesc(Long villaId, String status);
}
