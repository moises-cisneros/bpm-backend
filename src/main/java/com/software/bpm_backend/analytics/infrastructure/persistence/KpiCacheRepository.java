package com.software.bpm_backend.analytics.infrastructure.persistence;

import com.software.bpm_backend.analytics.domain.model.KpiCache;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Repositorio para la colección 'kpi_cache' (BE-40/41).
 */
@Repository
public interface KpiCacheRepository extends MongoRepository<KpiCache, String> {

    Optional<KpiCache> findByPolicyId(String policyId);
}
