package com.software.bpm_backend.document.application;

import com.software.bpm_backend.document.domain.exception.DocumentNotFoundException;
import com.software.bpm_backend.document.domain.exception.DocumentPermissionDeniedException;
import com.software.bpm_backend.document.domain.model.AuditAction;
import com.software.bpm_backend.document.domain.model.DocumentAuditLog;
import com.software.bpm_backend.document.domain.model.DocumentRecord;
import com.software.bpm_backend.document.infrastructure.persistence.DocumentAuditLogRepository;
import com.software.bpm_backend.document.infrastructure.persistence.DocumentRepository;
import com.software.bpm_backend.policy.domain.model.DocumentPermission;
import com.software.bpm_backend.policy.domain.model.Node;
import com.software.bpm_backend.policy.domain.model.Policy;
import com.software.bpm_backend.policy.infrastructure.persistence.PolicyRepository;
import com.software.bpm_backend.workflow.domain.model.ProcessInstance;
import com.software.bpm_backend.workflow.domain.model.TaskStatus;
import com.software.bpm_backend.workflow.infrastructure.persistence.ProcessInstanceRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Servicio de gestión documental con AWS S3 (BE-28/29/30/32).
 *
 * ARCHITECTURE §9 — Flujo de Upload:
 * 1. Verificar permiso documental del nodo activo del usuario (BE-32).
 * 2. Subir archivo a S3 con key: tramites/{processId}/{uuid}/{filename}.
 * 3. Persistir metadata en colección 'documents'.
 * 4. Registrar entrada en audit log (delegado a AuditLogService).
 *
 * ARCHITECTURE §9 — Flujo de Descarga:
 * 1. Verificar permiso documental (VIEW_ONLY, VIEW_EDIT o FULL_ACCESS).
 * 2. Generar URL pre-firmada con TTL de 15 minutos.
 * 3. Registrar acción VIEW en audit log.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DocumentService {

        private static final Duration PRESIGNED_URL_TTL = Duration.ofMinutes(15);

        private final S3Client s3Client;
        private final S3Presigner s3Presigner;
        private final DocumentRepository documentRepository;
        private final DocumentAuditLogRepository auditLogRepository;
        private final ProcessInstanceRepository processInstanceRepository;
        private final PolicyRepository policyRepository;

        @Value("${flowgov.aws.s3-bucket}")
        private String s3Bucket;

        /**
         * Sube un archivo a S3 y persiste la metadata en MongoDB (BE-28/32).
         *
         * @param file              Archivo multipart del request
         * @param processInstanceId ID del trámite
         * @param nodeId            ID del nodo activo del funcionario
         * @param uploadedByUserId  ID del funcionario que sube
         * @param ipOrigin          IP de origen para audit log
         * @return DocumentRecord persistido
         */
        public DocumentRecord uploadDocument(MultipartFile file,
                        @NonNull String processInstanceId,
                        String nodeId,
                        String uploadedByUserId,
                        String ipOrigin) throws IOException {
                String originalFilename = file.getOriginalFilename() != null
                                ? file.getOriginalFilename()
                                : "archivo";
                return uploadDocumentBytes(file.getBytes(), originalFilename, file.getContentType(),
                                processInstanceId, nodeId, uploadedByUserId, ipOrigin);
        }

        @SuppressWarnings("null")
        public DocumentRecord uploadDocumentBytes(byte[] fileBytes,
                        String originalFilename,
                        String contentType,
                        @NonNull String processInstanceId,
                        String nodeId,
                        String uploadedByUserId,
                        String ipOrigin) {
                // BE-32: Verificar permiso documental del nodo activo
                verifyDocumentPermission(processInstanceId, nodeId, uploadedByUserId,
                                DocumentPermission.VIEW_EDIT);

                String uuid = UUID.randomUUID().toString();
                String s3Key = "tramites/" + processInstanceId + "/" + uuid + "/" + originalFilename;

                // Subir a S3
                PutObjectRequest putRequest = PutObjectRequest.builder()
                                .bucket(s3Bucket)
                                .key(s3Key)
                                .contentType(contentType)
                                .build();

                s3Client.putObject(putRequest, RequestBody.fromBytes(fileBytes));
                log.info("[S3 UPLOAD] Archivo subido. processId='{}', nodeId='{}', s3Key='{}'",
                                processInstanceId, nodeId, s3Key);

                // Persistir metadata
                DocumentRecord record = DocumentRecord.builder()
                                .processInstanceId(processInstanceId)
                                .nodeId(nodeId)
                                .name(originalFilename)
                                .mimeType(contentType)
                                .s3Key(s3Key)
                                .s3Bucket(s3Bucket)
                                .uploadedBy(uploadedByUserId)
                                .uploadedAt(Instant.now())
                                .version(1)
                                .build();

                DocumentRecord saved = documentRepository.save(record);

                // Registrar en audit log (BE-34)
                DocumentAuditLog auditLog = DocumentAuditLog.builder()
                                .documentId(saved.getId())
                                .processInstanceId(processInstanceId)
                                .userId(uploadedByUserId)
                                .action(AuditAction.UPLOAD)
                                .nodeId(nodeId)
                                .timestamp(Instant.now())
                                .ipOrigin(ipOrigin)
                                .build();
                auditLogRepository.save(auditLog);

                return saved;
        }

        /**
         * Genera una URL pre-firmada con TTL de 15 minutos (BE-29/30).
         *
         * @param documentId       ID del documento a descargar
         * @param requestingUserId ID del usuario que solicita la descarga
         * @param nodeId           ID del nodo activo (para verificar permiso)
         * @param ipOrigin         IP para audit log
         * @return URL firmada S3
         */
        @SuppressWarnings("null")
        public String generatePresignedUrl(@NonNull String documentId,
                        String requestingUserId,
                        String nodeId,
                        String ipOrigin) {
                DocumentRecord record = documentRepository.findById(documentId)
                                .orElseThrow(() -> new DocumentNotFoundException(documentId));

                // BE-32: Verificar permiso de lectura (VIEW_ONLY o superior)
                verifyDocumentPermission(record.getProcessInstanceId(), nodeId, requestingUserId,
                                DocumentPermission.VIEW_ONLY);

                // Generar URL pre-firmada
                GetObjectRequest getRequest = GetObjectRequest.builder()
                                .bucket(record.getS3Bucket())
                                .key(record.getS3Key())
                                .build();

                GetObjectPresignRequest presignRequest = GetObjectPresignRequest.builder()
                                .signatureDuration(PRESIGNED_URL_TTL)
                                .getObjectRequest(getRequest)
                                .build();

                PresignedGetObjectRequest presigned = s3Presigner.presignGetObject(presignRequest);
                String signedUrl = presigned.url().toString();

                log.info("[S3 PRESIGN] URL generada. documentId='{}', userId='{}', ttl=15min",
                                documentId, requestingUserId);

                // Registrar VIEW en audit log (BE-34)
                DocumentAuditLog auditLog = DocumentAuditLog.builder()
                                .documentId(documentId)
                                .processInstanceId(record.getProcessInstanceId())
                                .userId(requestingUserId)
                                .action(AuditAction.VIEW)
                                .nodeId(nodeId)
                                .timestamp(Instant.now())
                                .ipOrigin(ipOrigin)
                                .build();
                auditLogRepository.save(auditLog);

                return signedUrl;
        }

        /**
         * Lista todos los documentos de un trámite.
         */
        public List<DocumentRecord> listByProcessInstance(String processInstanceId) {
                return documentRepository.findByProcessInstanceId(processInstanceId);
        }

        /**
         * Verifica que el usuario tenga el permiso documental requerido en su nodo
         * activo (BE-32).
         *
         * Algoritmo:
         * 1. Obtener el nodo activo (IN_PROGRESS) del usuario en el trámite.
         * 2. Comparar el documentPermission del nodo con el nivel requerido.
         * 3. Si es insuficiente → lanzar DocumentPermissionDeniedException.
         */
        private void verifyDocumentPermission(@NonNull String processInstanceId,
                        String nodeId,
                        String userId,
                        DocumentPermission requiredPermission) {
                ProcessInstance instance = processInstanceRepository.findById(processInstanceId)
                                .orElseThrow(() -> new IllegalArgumentException(
                                                "Trámite no encontrado: " + processInstanceId));

                String policyId = instance.getPolicy() != null ? instance.getPolicy().getPolicyId() : null;
                if (policyId == null) {
                        throw new IllegalArgumentException("El trámite no tiene política asociada");
                }

                Policy policy = policyRepository.findById(policyId)
                                .orElseThrow(() -> new IllegalArgumentException(
                                                "Política no encontrada: " + policyId));

                // Buscar el nodo en la política para obtener su documentPermission
                Node targetNode = policy.getNodes().stream()
                                .filter(n -> n != null && n.getId() != null && n.getId().equals(nodeId))
                                .findFirst()
                                .orElse(null);

                if (targetNode == null) {
                        // Si el nodo no existe en la política, denegar por defecto
                        throw new DocumentPermissionDeniedException(userId, processInstanceId,
                                        requiredPermission.name());
                }

                DocumentPermission nodePermission = targetNode.getDocumentPermission() != null
                                ? targetNode.getDocumentPermission()
                                : DocumentPermission.NONE;

                // Verificar que la tarea del usuario esté asignada (IN_PROGRESS) en el nodo
                // correcto
                boolean userHasActiveTaskInNode = instance.getTaskRecords().stream()
                                .anyMatch(t -> t.getNodeId().equals(nodeId)
                                                && userId.equals(t.getAssigneeId())
                                                && t.getStatus() == TaskStatus.IN_PROGRESS);

                if (!userHasActiveTaskInNode) {
                        throw new DocumentPermissionDeniedException(userId, processInstanceId,
                                        requiredPermission.name());
                }

                // Comprobar nivel de permiso (jerarquía: FULL_ACCESS > VIEW_EDIT > VIEW_ONLY >
                // NONE)
                int nodeLevel = permissionLevel(nodePermission);
                int requiredLevel = permissionLevel(requiredPermission);

                if (nodeLevel < requiredLevel) {
                        throw new DocumentPermissionDeniedException(userId, processInstanceId,
                                        requiredPermission.name());
                }
        }

        private int permissionLevel(DocumentPermission permission) {
                return switch (permission) {
                        case NONE -> 0;
                        case VIEW_ONLY -> 1;
                        case VIEW_EDIT -> 2;
                        case FULL_ACCESS -> 3;
                };
        }
}
