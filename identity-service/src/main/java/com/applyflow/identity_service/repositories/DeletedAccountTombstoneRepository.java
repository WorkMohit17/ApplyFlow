package com.applyflow.identity_service.repositories;

import com.applyflow.identity_service.entities.DeletedAccountTombstoneEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DeletedAccountTombstoneRepository extends JpaRepository<DeletedAccountTombstoneEntity, Long> {
}