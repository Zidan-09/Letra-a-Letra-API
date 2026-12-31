package com.letraaletra.api.features.friend.infrastructure.cache;

import com.letraaletra.api.features.friend.application.output.GetFriendListOutput;
import com.letraaletra.api.features.friend.application.output.GetFriendPendingRequestsOutput;
import com.letraaletra.api.features.friend.application.output.GetSentPendingRequestsOutput;
import com.letraaletra.api.features.inventory.infrastructure.cache.UserItemSnapshot;
import com.letraaletra.api.features.user.application.output.EquippedItem;
import com.letraaletra.api.features.user.domain.User;
import com.letraaletra.api.shared.infrastructure.cache.PageSnapshot;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Snapshots serializaveis das tres leituras sociais (REDIS_CACHE_PLAN.md Fase 5).
 *
 * <p>Usuarios usam {@link FriendUserSnapshot} (sem segredos) e equipados
 * reusam {@link UserItemSnapshot}. As listas sao paginadas e os equipados
 * ja vem em lote, entao o snapshot completo e viavel — o fallback do plano
 * (cachear sem equipados) so seria necessario se o payload crescesse.</p>
 */
public final class FriendViewsSnapshot {

    private FriendViewsSnapshot() {
    }

    public record FriendList(
            PageSnapshot<FriendSnapshot> friends,
            Map<UUID, FriendUserSnapshot> users,
            Map<UUID, List<UserItemSnapshot>> equippedByUser
    ) {

        public static FriendList fromOutput(GetFriendListOutput output) {
            return new FriendList(
                    PageSnapshot.fromPage(output.friends().map(FriendSnapshot::fromDomain)),
                    toSnapshots(output.users()),
                    equipped(output.equippedByUser()));
        }

        public GetFriendListOutput toOutput() {
            return new GetFriendListOutput(
                    friends.toPageResult(FriendSnapshot::toDomain),
                    toDomainUsers(users),
                    domainEquipped(equippedByUser));
        }
    }

    public record PendingReceived(
            List<FriendSnapshot> requests,
            Map<UUID, FriendUserSnapshot> users,
            Map<UUID, List<UserItemSnapshot>> equippedByUser
    ) {

        public static PendingReceived fromOutput(GetFriendPendingRequestsOutput output) {
            return new PendingReceived(
                    output.requests().stream().map(FriendSnapshot::fromDomain).toList(),
                    toSnapshots(output.users()),
                    equipped(output.equippedByUser()));
        }

        public GetFriendPendingRequestsOutput toOutput() {
            return new GetFriendPendingRequestsOutput(
                    requests().stream().map(FriendSnapshot::toDomain).toList(),
                    toDomainUsers(users),
                    domainEquipped(equippedByUser));
        }
    }

    public record PendingSent(
            List<FriendSnapshot> requests,
            Map<UUID, FriendUserSnapshot> users
    ) {

        public static PendingSent fromOutput(GetSentPendingRequestsOutput output) {
            return new PendingSent(
                    output.requests().stream().map(FriendSnapshot::fromDomain).toList(),
                    toSnapshots(output.users()));
        }

        public GetSentPendingRequestsOutput toOutput() {
            return new GetSentPendingRequestsOutput(
                    requests().stream().map(FriendSnapshot::toDomain).toList(),
                    toDomainUsers(users));
        }
    }

    private static Map<UUID, FriendUserSnapshot> toSnapshots(Map<UUID, User> users) {
        Map<UUID, FriendUserSnapshot> result = new LinkedHashMap<>();
        if (users != null) {
            users.forEach((id, user) -> result.put(id, FriendUserSnapshot.fromDomain(user)));
        }
        return result;
    }

    private static Map<UUID, User> toDomainUsers(Map<UUID, FriendUserSnapshot> users) {
        Map<UUID, User> result = new LinkedHashMap<>();
        if (users != null) {
            users.forEach((id, snapshot) -> result.put(id, snapshot.toDomain()));
        }
        return result;
    }

    private static Map<UUID, List<UserItemSnapshot>> equipped(Map<UUID, List<EquippedItem>> equippedByUser) {
        Map<UUID, List<UserItemSnapshot>> result = new LinkedHashMap<>();
        if (equippedByUser != null) {
            equippedByUser.forEach((id, items) -> result.put(id,
                    items == null ? List.of() : items.stream().map(UserItemSnapshot::fromEquipped).toList()));
        }
        return result;
    }

    private static Map<UUID, List<EquippedItem>> domainEquipped(Map<UUID, List<UserItemSnapshot>> equippedByUser) {
        Map<UUID, List<EquippedItem>> result = new LinkedHashMap<>();
        if (equippedByUser != null) {
            equippedByUser.forEach((id, items) -> result.put(id,
                    items == null ? List.of() : items.stream().map(UserItemSnapshot::toEquipped).toList()));
        }
        return result;
    }
}
