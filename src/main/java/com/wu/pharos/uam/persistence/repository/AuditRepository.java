package com.wu.pharos.uam.persistence.repository;

import com.wu.pharos.uam.persistence.entity.AuditEventEntity;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.*;

public interface AuditRepository extends JpaRepository<AuditEventEntity, UUID> {
  Slice<AuditEventEntity> findAllBy(Pageable pageable);

  Slice<AuditEventEntity> findByEmployeeId(String employeeId, Pageable pageable);

  Optional<AuditEventEntity> findFirstByEmployeeIdAndActionOrderByProcessedAtDescEventIdDesc(String employeeId, String action);
}
