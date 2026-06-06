package com.software.bpm_backend.shared.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/**
 * Configuración del cliente AWS S3 (BE-27).
 *
 * ARCHITECTURE §9 — Gestión Documental con AWS S3:
 * - Usa AWS SDK for Java v2 (software.amazon.awssdk).
 * - Las credenciales se leen de application.properties (nunca hardcoded).
 * - Expone S3Client para uploads y S3Presigner para URLs firmadas (15 min TTL).
 */
@Configuration
public class S3Config {

    @Value("${flowgov.aws.region}")
    private String region;

    @Value("${flowgov.aws.access-key}")
    private String accessKey;

    @Value("${flowgov.aws.secret-key}")
    private String secretKey;

    /**
     * Cliente S3 para operaciones de upload (putObject).
     * Usa StaticCredentialsProvider con las credenciales de application.properties.
     */
    @Bean
    public S3Client s3Client() {
        return S3Client.builder()
                .region(Region.of(region))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(accessKey, secretKey)))
                .build();
    }

    /**
     * Presigner para generar URLs firmadas con TTL de 15 minutos (BE-29).
     * Se necesita un Presigner separado del S3Client estándar.
     */
    @Bean
    public S3Presigner s3Presigner() {
        return S3Presigner.builder()
                .region(Region.of(region))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(accessKey, secretKey)))
                .build();
    }
}
