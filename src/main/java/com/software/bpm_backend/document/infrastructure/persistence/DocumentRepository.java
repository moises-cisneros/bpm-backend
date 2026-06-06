package com.software.bpm_backend.document.infrastructure.persistence;

import com.software.bpm_backend.document.domain.model.DocumentRecord;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Repositorio para la colección 'documents'.
 * La operación de upload delega a S3 en DocumentService; aquí solo se persiste metadata.
 */
@Repository
public interface DocumentRepository extends MongoRepository<DocumentRecord, String> {

    List<DocumentRecord> findByProcessInstanceId(String processInstanceId);

    List<DocumentRecord> findByProcessInstanceIdAndNodeId(String processInstanceId, String nodeId);

    long countByProcessInstanceId(String processInstanceId);
}
