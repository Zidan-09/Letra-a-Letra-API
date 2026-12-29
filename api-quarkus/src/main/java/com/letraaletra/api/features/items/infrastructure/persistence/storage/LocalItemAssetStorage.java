package com.letraaletra.api.features.items.infrastructure.persistence.storage;

import com.letraaletra.api.features.items.domain.ItemSlug;
import com.letraaletra.api.features.items.domain.equippable.EquippableCategory;
import com.letraaletra.api.features.items.domain.repository.ItemAssetStorage;
import jakarta.enterprise.context.ApplicationScoped;
import org.jboss.logging.Logger;

/**
 * Port Quarkus do {@code LocalItemAssetStorage} Spring ({@code @Profile("!prod")}):
 * nao faz I/O, apenas calcula a chave do asset. Selecionado em runtime pelo
 * {@code ItemAssetStorageRouter} (demais profiles usam o cloud/R2).
 */
@ApplicationScoped
@LocalItemStorage
public class LocalItemAssetStorage implements ItemAssetStorage {

    private static final Logger logger = Logger.getLogger(LocalItemAssetStorage.class);

    @Override
    public String upload(byte[] file, String fileName, EquippableCategory category) {
        try {
            return category.name() + "/" + ItemSlug.from(fileName).value() + ".webp";
        } catch (Exception e) {
            logger.error("Error on upload asset to CDN");

            throw e;
        }
    }

    @Override
    public String copy(String oldPath, String newName, EquippableCategory newCategory) {
        try {
            return newCategory.name() + "/" + ItemSlug.from(newName).value() + ".webp";
        } catch (Exception e) {
            logger.error("Error to move asset on CDN");

            throw e;
        }
    }

    @Override
    public void delete(String assetPath) {
    }
}
