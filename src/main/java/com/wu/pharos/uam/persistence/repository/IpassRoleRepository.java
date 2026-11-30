package com.wu.pharos.uam.persistence.repository;

import com.wu.pharos.uam.persistence.entity.IpassRoleEntity;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IpassRoleRepository extends JpaRepository<IpassRoleEntity, UUID> {
  Optional<IpassRoleEntity> findByEntitlementValue(String entitlementValue);
}
