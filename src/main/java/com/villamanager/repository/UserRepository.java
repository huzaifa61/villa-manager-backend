package com.villamanager.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import jakarta.persistence.LockModeType;
import org.springframework.stereotype.Repository;
import com.villamanager.entity.User;
import com.villamanager.entity.UserRole;

import java.util.List;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmail(String email);
    Optional<User> findByEmailIgnoreCase(String email);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<User> findByInviteToken(String inviteToken);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findByIdForInvitation(Long id);
    Boolean existsByEmail(String email);
    Boolean existsByEmailIgnoreCase(String email);
    List<User> findByVillaId(Long villaId);
    List<User> findByVillaIdAndRole(Long villaId, UserRole role);
}
