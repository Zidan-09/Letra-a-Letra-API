package com.letraaletra.api.features.items.infrastructure.persistence.storage;

import com.letraaletra.api.features.items.domain.equippable.EquippableCategory;
import com.letraaletra.api.features.items.domain.repository.ItemAssetStorage;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

/**
 * Seleciona o {@link ItemAssetStorage} pelo profile ativo, espelhando o
 * {@code @Profile} runtime do Spring: profile "prod" usa o Cloudflare R2;
 * demais profiles usam o armazenamento local (sem I/O).
 * {@code @IfBuildProfile}/{@code @UnlessBuildProfile} sao build-time e
 * nao servem para o JAR empacotado com {@code QUARKUS_PROFILE=test}
 * (o build default registra o bean "prod"). Os beans reais usam
 * qualifiers proprios, deixando este como unico {@code @Default}.
 */
@ApplicationScoped
public class ItemAssetStorageRouter implements ItemAssetStorage {

    @Inject
    @CloudItemStorage
    ItemAssetStorage cloud;

    @Inject
    @LocalItemStorage
    ItemAssetStorage local;

    @ConfigProperty(name = "quarkus.profile", defaultValue = "prod")
    String profile;

    private ItemAssetStorage delegate() {
        return "prod".equals(profile) ? cloud : local;
    }

    @Override
    public String upload(byte[] file, String fileName, EquippableCategory category) {
        return delegate().upload(file, fileName, category);
    }

    @Override
    public String copy(String oldPath, String newName, EquippableCategory newCategory) {
        return delegate().copy(oldPath, newName, newCategory);
    }

    @Override
    public void delete(String assetPath) {
        delegate().delete(assetPath);
    }
}
