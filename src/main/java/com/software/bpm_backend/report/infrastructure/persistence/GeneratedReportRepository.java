package com.software.bpm_backend.report.infrastructure.persistence;

import com.software.bpm_backend.report.domain.model.GeneratedReport;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface GeneratedReportRepository extends MongoRepository<GeneratedReport, String> {
}
