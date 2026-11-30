package com.wu.pharos.uam.persistence.repository;

import com.wu.pharos.uam.persistence.entity.EmployeeEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EmployeeRepository extends JpaRepository<EmployeeEntity, String> {
  boolean existsByOktaAccountIdAndEmployeeIdNot(String oktaAccountId, String employeeId);
}
