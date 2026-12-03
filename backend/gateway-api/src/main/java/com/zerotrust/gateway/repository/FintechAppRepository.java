package com.zerotrust.gateway.repository;

import com.zerotrust.gateway.entity.FintechAppEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface FintechAppRepository extends JpaRepository<FintechAppEntity, UUID> {
    Optional<FintechAppEntity> findByNameIgnoreCase(String name);
}
