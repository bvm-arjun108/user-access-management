package com.wu.pharos.uam.persistence.repository;

import com.wu.pharos.uam.persistence.entity.EmployeeEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.*;

public interface EmployeeRepository extends JpaRepository<EmployeeEntity, String> {
  boolean existsByOktaAccountId(String oktaAccountId);

  Slice<EmployeeEntity> findAllBy(Pageable pageable);

  // EXISTS keeps each account once even when it has multiple roles with the same display name.
  @Query("select e from EmployeeEntity e where exists (select 1 from RoleAssignmentEntity a "
      + "where a.employee = e and a.role.displayName = :roleDisplayName)")
  Slice<EmployeeEntity> findByRoleDisplayName(@Param("roleDisplayName") String roleDisplayName, Pageable pageable);
}
