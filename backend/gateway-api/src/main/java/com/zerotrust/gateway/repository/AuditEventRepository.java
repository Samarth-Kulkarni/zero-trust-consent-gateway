package com.zerotrust.gateway.repository;

import com.zerotrust.gateway.entity.AuditEventEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface AuditEventRepository extends JpaRepository<AuditEventEntity, UUID> {
    List<AuditEventEntity> findByActorIdOrderByTimestampDesc(UUID actorId);
    List<AuditEventEntity> findByTargetIdOrderByTimestampDesc(UUID targetId);
    List<AuditEventEntity> findByActionOrderByTimestampDesc(String action);
    List<AuditEventEntity> findByActorIdAndActionOrderByTimestampDesc(UUID actorId, String action);
    List<AuditEventEntity> findAllByOrderByTimestampDesc();
}
