package com.villamanager.repository;

import com.villamanager.entity.DocumentRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface DocumentRecordRepository extends JpaRepository<DocumentRecord, Long> {
    List<DocumentRecord> findByVillaId(Long villaId);
    void deleteByVillaId(Long villaId);
}
