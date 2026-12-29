package com.letraaletra.api.features.items.infrastructure.persistence.storage;

import com.letraaletra.api.features.items.domain.ItemSlug;
import com.letraaletra.api.features.items.domain.equippable.EquippableCategory;
import com.letraaletra.api.features.items.domain.repository.ItemAssetStorage;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.CopyObjectRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

/**
 * Port Quarkus do {@code CloudflareR2ItemAssetStorage} Spring
 * ({@code @Profile("prod")}): upload/copy/delete no bucket R2 via S3 SDK.
 * Selecionado em runtime pelo {@code ItemAssetStorageRouter} quando o
 * profile ativo e "prod".
 */
@ApplicationScoped
@CloudItemStorage
public class CloudflareR2ItemAssetStorage implements ItemAssetStorage {

    private static final Logger logger = Logger.getLogger(CloudflareR2ItemAssetStorage.class);

    @Inject
    S3Client s3Client;

    @ConfigProperty(name = "app.cloudflare.r2.bucket")
    String bucket;

    @ConfigProperty(name = "app.cloudflare.r2.public-url")
    String publicUrl;

    @Override
    public String upload(byte[] file, String fileName, EquippableCategory category) {
        try {
            String nameSaved = category.name() + "/" + ItemSlug.from(fileName).value() + ".webp";

            s3Client.putObject(
                    PutObjectRequest.builder()
                            .bucket(bucket)
                            .key(nameSaved)
                            .contentType("image/webp")
                            .build(),
                    RequestBody.fromBytes(file)
            );

            return nameSaved;
        } catch (Exception e) {
            logger.error("Error on upload asset to CDN");

            throw e;
        }
    }

    @Override
    public String copy(String oldPath, String newName, EquippableCategory newCategory) {
        try {
            String nameSaved = newCategory.name() + "/" + ItemSlug.from(newName).value() + ".webp";

            s3Client.copyObject(
                    CopyObjectRequest.builder()
                            .sourceBucket(bucket)
                            .sourceKey(oldPath)
                            .destinationBucket(bucket)
                            .destinationKey(nameSaved)
                            .build()
            );

            return nameSaved;
        } catch (Exception e) {
            logger.error("Error to move asset on CDN");

            throw e;
        }
    }

    @Override
    public void delete(String assetPath) {
        try {
            s3Client.deleteObject(
                    DeleteObjectRequest.builder()
                            .bucket(bucket)
                            .key(assetPath)
                            .build()
            );
        } catch (Exception e) {
            logger.error("Error on delete asset from CDN");

            throw e;
        }
    }
}
