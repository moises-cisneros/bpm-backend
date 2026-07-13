package com.software.bpm_backend.document.application;

import com.software.bpm_backend.document.domain.model.AuditAction;
import com.software.bpm_backend.document.domain.model.DocumentRecord;
import com.software.bpm_backend.document.infrastructure.persistence.DocumentRepository;
import com.software.bpm_backend.policy.domain.model.DocumentPermission;
import com.software.bpm_backend.workflow.domain.model.SystemUser;
import com.software.bpm_backend.workflow.infrastructure.persistence.UserRepository;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.time.Instant;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class OnlyOfficeService {

    private final DocumentService documentService;
    private final AuditLogService auditLogService;
    private final DocumentRepository documentRepository;
    private final UserRepository userRepository;
    private final S3Client s3Client;

    @Value("${flowgov.onlyoffice.jwt-secret:default-test-secret}")
    private String jwtSecret;

    @Value("${flowgov.onlyoffice.document-server-url:http://localhost:8080}")
    private String documentServerUrl;

    @Value("${flowgov.onlyoffice.callback-url:http://localhost:8080}")
    private String callbackBaseUrl;

    @Value("${flowgov.aws.s3-bucket:default-bucket}")
    private String bucketName;

    /**
     * Genera la configuración para inicializar el editor OnlyOffice.
     */
    public Map<String, Object> generateEditorConfig(String documentId, String userEmail, String processInstanceId,
            DocumentPermission permission, String nodeId, String ipAddress) {
        DocumentRecord doc = documentRepository.findById(documentId)
                .orElseThrow(() -> new IllegalArgumentException("Documento no encontrado"));

        SystemUser user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado"));

        String downloadUrl = documentService.generatePresignedUrl(documentId, user.getId(), nodeId, ipAddress);

        String documentType = doc.getName().endsWith(".pdf") ? "pdf" : "word";
        String fileType = doc.getName().substring(doc.getName().lastIndexOf('.') + 1);

        String mode = permission == DocumentPermission.VIEW_EDIT ? "edit" : "view";

        Map<String, Object> documentMap = new HashMap<>();
        documentMap.put("fileType", fileType);
        documentMap.put("key", documentId + "-" + doc.getVersion());
        documentMap.put("title", doc.getName());
        documentMap.put("url", downloadUrl);

        Map<String, Object> userMap = new HashMap<>();
        userMap.put("id", user.getId());
        userMap.put("name", user.getFirstName() + " " + user.getLastName());

        Map<String, Object> editorConfig = new HashMap<>();
        editorConfig.put("callbackUrl", callbackBaseUrl + "/api/webhooks/onlyoffice?docId=" + documentId);
        editorConfig.put("mode", mode);
        editorConfig.put("user", userMap);

        Map<String, Object> config = new HashMap<>();
        config.put("document", documentMap);
        config.put("documentType", documentType);
        config.put("editorConfig", editorConfig);

        // Generar JWT para la configuración
        Key key = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
        String token = Jwts.builder()
                .setClaims(config)
                .signWith(key, SignatureAlgorithm.HS256)
                .compact();

        config.put("token", token);
        return config;
    }

    /**
     * Procesa el callback de OnlyOffice asíncronamente.
     */
    @Async
    public void processCallback(String docId, Map<String, Object> payload) {
        try {
            Integer status = (Integer) payload.get("status");
            if (status == 2 || status == 6) { // 2 = ready for saving, 6 = ready for saving (force save)
                String downloadUri = (String) payload.get("url");
                log.info("Descargando archivo modificado desde: {}", downloadUri);

                DocumentRecord doc = documentRepository.findById(docId)
                        .orElseThrow(() -> new IllegalArgumentException("Documento no encontrado"));

                try (InputStream in = new URL(downloadUri).openStream()) {
                    PutObjectRequest putObjectRequest = PutObjectRequest.builder()
                            .bucket(bucketName)
                            .key(doc.getS3Key())
                            .contentType(doc.getMimeType())
                            .build();

                    s3Client.putObject(putObjectRequest, RequestBody.fromBytes(in.readAllBytes()));

                    // Auditar
                    doc.setVersion(doc.getVersion() + 1);
                    documentRepository.save(doc);

                    auditLogService.log(
                            "ONLYOFFICE_SYSTEM",
                            docId,
                            doc.getProcessInstanceId(),
                            AuditAction.MODIFY,
                            "SYSTEM_NODE",
                            "127.0.0.1");
                    log.info("Documento {} sobreescrito exitosamente en S3 por OnlyOffice.", docId);
                }
            }
        } catch (Exception e) {
            log.error("Error al procesar el callback de OnlyOffice para el documento {}", docId, e);
        }
    }
}
