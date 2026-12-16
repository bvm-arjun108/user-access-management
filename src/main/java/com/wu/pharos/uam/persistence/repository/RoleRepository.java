package com.wu.pharos.uam.persistence.repository;

import com.wu.pharos.uam.persistence.entity.RoleEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.*;

public interface RoleRepository extends JpaRepository<RoleEntity, String> {
  Slice<RoleEntity> findAllBy(Pageable pageable);
}
