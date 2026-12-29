package com.letraaletra.api.features.items.infrastructure.config;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

import java.net.URI;

/**
 * Port Quarkus do {@code ItemAssetStorageConfig} Spring (Fase 7, onda 3):
 * {@code @Produces} do client S3 do Cloudflare R2 (mesmas credenciais/endpoint).
 */
@ApplicationScoped
public class ItemAssetStorageConfig {

    @Produces
    @ApplicationScoped
    public S3Client itemAssetS3Client(
            @ConfigProperty(name = "app.cloudflare.r2.account-id") String accountId,
            @ConfigProperty(name = "app.cloudflare.r2.access-key") String accessKey,
            @ConfigProperty(name = "app.cloudflare.r2.secret-key") String secretKey
    ) {
        return S3Client.builder()
                .endpointOverride(
                        URI.create(
                                "https://" +
                                accountId +
                                ".r2.cloudflarestorage.com"
                        )
                )
                .credentialsProvider(
                        StaticCredentialsProvider.create(
                                AwsBasicCredentials.create(
                                        accessKey,
                                        secretKey
                                )
                        )
                )
                .region(Region.US_EAST_1)
                .build();
    }
}
