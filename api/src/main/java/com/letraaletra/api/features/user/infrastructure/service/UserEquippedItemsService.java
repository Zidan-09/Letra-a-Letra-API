package com.letraaletra.api.features.user.infrastructure.service;

import com.letraaletra.api.features.items.domain.equippable.EquippableContext;
import com.letraaletra.api.features.items.domain.equippable.EquippableItem;
import com.letraaletra.api.features.items.domain.Item;
import com.letraaletra.api.features.inventory.domain.UserItem;
import com.letraaletra.api.features.inventory.domain.repository.InventoryRepository;
import com.letraaletra.api.features.items.domain.repository.ItemRepository;
import com.letraaletra.api.features.user.application.output.EquippedItem;
import com.letraaletra.api.features.user.application.port.UserEquippedItemsProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class UserEquippedItemsService implements UserEquippedItemsProvider {
    private final InventoryRepository inventoryRepository;
    private final ItemRepository itemRepository;

    @Override
    public List<EquippedItem> equipped(UUID ownerId) {
        if (ownerId == null) {
            return List.of();
        }
        return equippedFor(List.of(ownerId)).getOrDefault(ownerId, List.of());
    }

    @Override
    public Map<UUID, List<EquippedItem>> equippedFor(Collection<UUID> ownerIds) {
        Map<UUID, List<EquippedItem>> result = new LinkedHashMap<>();
        if (ownerIds == null || ownerIds.isEmpty()) {
            return result;
        }
        for (UUID ownerId : ownerIds) {
            result.putIfAbsent(ownerId, List.of());
        }

        Map<UUID, List<UserItem>> inventoryByOwner = inventoryRepository.findItemsByOwners(ownerIds);
        Set<UUID> definitionIds = inventoryByOwner.values().stream()
                .flatMap(List::stream)
                .filter(UserItem::isEquipped)
                .map(UserItem::getItemId)
                .collect(Collectors.toCollection(LinkedHashSet::new));

        Map<UUID, Item> definitionsById = itemRepository.findByIds(definitionIds).stream()
                .collect(Collectors.toMap(Item::getId, item -> item, (a, b) -> a, LinkedHashMap::new));

        for (Map.Entry<UUID, List<UserItem>> entry : inventoryByOwner.entrySet()) {
            List<EquippedItem> equippedItems = new ArrayList<>();
            for (UserItem owned : entry.getValue()) {
                if (!owned.isEquipped()) {
                    continue;
                }
                Item item = definitionsById.get(owned.getItemId());
                if (!(item instanceof EquippableItem equippable) || equippable.getContext() != EquippableContext.PROFILE) {
                    continue;
                }
                equippedItems.add(new EquippedItem(owned, item));
            }
            result.put(entry.getKey(), equippedItems);
        }
        return result;
    }
}
