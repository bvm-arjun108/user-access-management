package com.wu.pharos.uam.persistence.repository;

import com.wu.pharos.uam.persistence.entity.IpassEventEntity;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface IpassEventRepository extends JpaRepository<IpassEventEntity, UUID> {
  // PostgreSQL conflict handling makes concurrent delivery of the same event safe.
  @Modifying
  @Query(value = """
      INSERT INTO pharos_uam.ipass_event(event_id,event_type,employee_id,okta_account_id,event_effective_at,payload)
      VALUES (:id,:type,:employee,:account,:effective,CAST(:payload AS jsonb)) ON CONFLICT(event_id) DO NOTHING
      """, nativeQuery = true)
  void receive(@Param("id") UUID id, @Param("type") String type, @Param("employee") String employee, @Param("account") String account,
      @Param("effective") Instant effective, @Param("payload") String payload);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select e from IpassEventEntity e where e.eventId = :id")
  Optional<IpassEventEntity> findLocked(@Param("id") UUID id);

  @Query(value = "SELECT payload = CAST(:payload AS jsonb) FROM pharos_uam.ipass_event WHERE event_id = :id", nativeQuery = true)
  boolean payloadMatches(@Param("id") UUID id, @Param("payload") String payload);
}
