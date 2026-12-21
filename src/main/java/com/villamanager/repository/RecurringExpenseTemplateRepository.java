package com.villamanager.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import com.villamanager.entity.RecurringExpenseTemplate;
import java.util.List;

@Repository
public interface RecurringExpenseTemplateRepository extends JpaRepository<RecurringExpenseTemplate, Long> {
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select t from RecurringExpenseTemplate t where t.villaId = :villaId order by t.id")
    List<RecurringExpenseTemplate> findLockedByVillaId(@org.springframework.data.repository.query.Param("villaId") Long villaId);
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select t from RecurringExpenseTemplate t where t.isActive = true order by t.id")
    List<RecurringExpenseTemplate> findActiveLocked();
    List<RecurringExpenseTemplate> findByVillaId(Long villaId);
    List<RecurringExpenseTemplate> findByIsActiveTrue();
    void deleteByVillaId(Long villaId);
}
