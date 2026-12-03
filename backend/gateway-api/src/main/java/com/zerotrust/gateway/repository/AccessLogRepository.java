package com.zerotrust.gateway.repository;

import com.zerotrust.gateway.entity.AccessLogEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface AccessLogRepository extends JpaRepository<AccessLogEntity, UUID> {
    List<AccessLogEntity> findByConsentIdOrderByTimestampDesc(UUID consentId);
}
