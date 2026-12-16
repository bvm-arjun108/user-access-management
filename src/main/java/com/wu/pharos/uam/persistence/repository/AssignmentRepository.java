package com.wu.pharos.uam.persistence.repository;

import com.wu.pharos.uam.persistence.entity.*;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface AssignmentRepository extends JpaRepository<RoleAssignmentEntity, AssignmentId> {
  @Query("select a from RoleAssignmentEntity a join fetch a.role where a.employee.employeeId in :employeeIds order by a.role."
      + "entitlementValue")
  List<RoleAssignmentEntity> findForAccounts(Collection<String> employeeIds);

  @Modifying
  @Query("delete from RoleAssignmentEntity a where a.employee.employeeId=:employeeId")
  void deleteForAccount(String employeeId);
}
