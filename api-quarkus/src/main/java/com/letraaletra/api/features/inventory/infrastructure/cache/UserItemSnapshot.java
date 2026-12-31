package com.letraaletra.api.features.inventory.infrastructure.cache;

import com.letraaletra.api.features.inventory.application.output.UserItemDetails;
import com.letraaletra.api.features.inventory.domain.UserItem;
import com.letraaletra.api.features.items.domain.Item;
import com.letraaletra.api.features.items.infrastructure.cache.ItemSnapshot;
import com.letraaletra.api.features.user.application.output.EquippedItem;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Snapshot serializavel de um {@link UserItem} + definicao do item.
 * Reusado pelo cache de inventario e pelos equipados do perfil.
 */
public record UserItemSnapshot(
        UUID ownerId,
        UUID itemId,
        int quantity,
        boolean equipped,
        LocalDateTime acquiredAt,
        LocalDateTime expiresAt,
        ItemSnapshot item
) {

    public static UserItemSnapshot fromDetails(UserItemDetails details) {
        return fromOwned(details.owned(), details.item());
    }

    public static UserItemSnapshot fromEquipped(EquippedItem equipped) {
        return fromOwned(equipped.owned(), equipped.item());
    }

    public static UserItemSnapshot fromOwned(UserItem owned, Item item) {
        return new UserItemSnapshot(
                owned.getOwnerId(),
                owned.getItemId(),
                owned.getQuantity(),
                owned.isEquipped(),
                owned.getAcquiredAt(),
                owned.getExpiresAt(),
                item == null ? null : ItemSnapshot.fromDomain(item));
    }

    public UserItem toOwned() {
        return UserItem.restore(ownerId, itemId, quantity, equipped, acquiredAt, expiresAt);
    }

    public Item toItem() {
        return item == null ? null : item.toDomain();
    }

    public UserItemDetails toDetails() {
        return new UserItemDetails(toOwned(), toItem());
    }

    public EquippedItem toEquipped() {
        return new EquippedItem(toOwned(), toItem());
    }
}
