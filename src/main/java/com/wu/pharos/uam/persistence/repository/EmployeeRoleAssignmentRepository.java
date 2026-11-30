package com.wu.pharos.uam.persistence.repository;

import com.wu.pharos.uam.persistence.entity.EmployeeRoleAssignmentEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EmployeeRoleAssignmentRepository extends JpaRepository<EmployeeRoleAssignmentEntity, UUID> {
  Optional<EmployeeRoleAssignmentEntity> findByEmployeeEmployeeIdAndRoleRoleIdAndRemovalObservedAtIsNull(String employeeId, UUID roleId);

  @EntityGraph(attributePaths = "role")
  List<EmployeeRoleAssignmentEntity> findByEmployeeEmployeeIdAndRemovalObservedAtIsNullOrderByAssignmentId(String employeeId);

  @EntityGraph(attributePaths = "role")
  List<EmployeeRoleAssignmentEntity> findByEmployeeEmployeeIdOrderByAssignmentId(String employeeId);
}
