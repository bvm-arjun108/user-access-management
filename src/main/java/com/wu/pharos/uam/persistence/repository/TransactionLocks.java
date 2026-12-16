package com.wu.pharos.uam.persistence.repository;

import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;

@Component
public class TransactionLocks {
  private final EntityManager entityManager;

  public TransactionLocks(EntityManager entityManager) {
    this.entityManager = entityManager;
  }

  // PostgreSQL transaction locks also serialize creation when there is no existing row.
  public void acquire(String key) {
    entityManager
      .createNativeQuery("SELECT true FROM pg_advisory_xact_lock(hashtextextended(:key,0))")
      .setParameter("key", key)
      .getSingleResult();
  }
}
