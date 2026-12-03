package com.zerotrust.gateway.repository;

import com.zerotrust.gateway.entity.ConsentEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ConsentRepository extends JpaRepository<ConsentEntity, UUID> {
    List<ConsentEntity> findByUserId(UUID userId);
    List<ConsentEntity> findByUserIdAndStatus(UUID userId, String status);
    Optional<ConsentEntity> findByUserIdAndAppIdAndStatus(UUID userId, UUID appId, String status);
}
