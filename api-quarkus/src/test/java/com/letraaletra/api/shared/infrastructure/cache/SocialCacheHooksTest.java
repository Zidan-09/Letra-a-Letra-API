package com.letraaletra.api.shared.infrastructure.cache;

import com.letraaletra.api.features.friend.domain.Friend;
import com.letraaletra.api.features.friend.domain.FriendStatus;
import com.letraaletra.api.features.friend.domain.FriendsPage;
import com.letraaletra.api.features.friend.domain.repository.FriendRepository;
import com.letraaletra.api.features.friend.infrastructure.cache.CachedFriendRepository;
import com.letraaletra.api.features.offers.domain.CoinType;
import com.letraaletra.api.features.shop.application.port.ShopPurchasePort;
import com.letraaletra.api.features.shop.application.port.ShopPurchaseResult;
import com.letraaletra.api.features.shop.infrastructure.cache.CachedShopPurchasePort;
import com.letraaletra.api.features.ticket.domain.Ticket;
import com.letraaletra.api.features.ticket.domain.TicketCategory;
import com.letraaletra.api.features.ticket.domain.TicketDetails;
import com.letraaletra.api.features.ticket.domain.TicketFilter;
import com.letraaletra.api.features.ticket.domain.TicketsPage;
import com.letraaletra.api.features.ticket.domain.repository.TicketRepository;
import com.letraaletra.api.features.ticket.infrastructure.cache.CachedTicketRepository;
import com.letraaletra.api.features.transaction.domain.OperationType;
import com.letraaletra.api.features.transaction.domain.Transaction;
import com.letraaletra.api.features.transaction.domain.TransactionDetails;
import com.letraaletra.api.features.transaction.domain.TransactionReason;
import com.letraaletra.api.features.transaction.domain.TransactionsPage;
import com.letraaletra.api.features.transaction.domain.repository.TransactionRepository;
import com.letraaletra.api.features.transaction.infrastructure.cache.CachedTransactionRepository;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.shared.infrastructure.websocket.AfterCommitRunner;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("SocialCacheHooks (REDIS_CACHE_PLAN Fase 5)")
class SocialCacheHooksTest {

    private InMemoryCachePort cache;
    private AfterCommitRunner afterCommit;
    private final UUID userA = UUID.randomUUID();
    private final UUID userB = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        cache = new InMemoryCachePort();
        afterCommit = new AfterCommitRunner(new ImmediateTransactionSynchronizationRegistry());
    }

    private String versionOf(String key) {
        return cache.get(key).orElse("0");
    }

    @Test
    @DisplayName("CachedFriendRepository.save bumpa amigos dos dois lados; leituras nao tocam o cache")
    void friendSaveShouldBumpBothSides() {
        FakeFriendRepository delegate = new FakeFriendRepository();
        CachedFriendRepository repository = new CachedFriendRepository(delegate, cache, afterCommit);
        Friend friend = Friend.restore(userA, userB, FriendStatus.ACCEPT, LocalDateTime.now());

        repository.save(friend);

        assertEquals(1, delegate.saveCalls.get());
        assertEquals("1", versionOf(SocialCacheKeys.friendsVersionKey(userA)));
        assertEquals("1", versionOf(SocialCacheKeys.friendsVersionKey(userB)));

        String listKey = SocialCacheKeys.friendsKey(userA,
                versionOf(SocialCacheKeys.friendsVersionKey(userA)), 0, 10, "");
        cache.set(listKey, "x", Duration.ofSeconds(30));
        repository.getFriends(userA, null);
        assertEquals(1, delegate.getFriendsCalls.get());
        assertTrue(cache.contains(listKey));
    }

    @Test
    @DisplayName("CachedTicketRepository.save bumpa tickets do dono (create/resolve)")
    void ticketSaveShouldBumpOwner() {
        FakeTicketRepository delegate = new FakeTicketRepository();
        CachedTicketRepository repository = new CachedTicketRepository(delegate, cache, afterCommit);
        Ticket ticket = Ticket.create(userA, TicketCategory.BUG, "subject here", "description here");

        repository.save(ticket);

        assertEquals(1, delegate.saveCalls.get());
        assertEquals("1", versionOf(SocialCacheKeys.ticketsVersionKey(userA)));
        assertEquals("0", versionOf(SocialCacheKeys.ticketsVersionKey(userB)));
    }

    @Test
    @DisplayName("CachedTransactionRepository.save bumpa transacoes do dono; leituras delegam")
    void transactionSaveShouldBumpOwner() {
        FakeTransactionRepository delegate = new FakeTransactionRepository();
        CachedTransactionRepository repository = new CachedTransactionRepository(delegate, cache, afterCommit);
        Transaction transaction = Transaction.create(userA, CoinType.SOFT, 50, 0, 50,
                OperationType.CREDIT, TransactionReason.ADMIN_GIVE, UUID.randomUUID());

        Transaction saved = repository.save(transaction);

        assertEquals(transaction, saved);
        assertEquals("1", versionOf(SocialCacheKeys.transactionsVersionKey(userA)));
        assertEquals("0", versionOf(SocialCacheKeys.transactionsVersionKey(userB)));

        repository.getByUserId(userA, null);
        assertEquals(1, delegate.getByUserIdCalls.get());
    }

    @Test
    @DisplayName("CachedShopPurchasePort bumpa transacoes do comprador apos compra")
    void purchaseShouldBumpTransactionsVersion() {
        AtomicInteger purchases = new AtomicInteger();
        ShopPurchasePort delegate = (userId, offerId) -> {
            purchases.incrementAndGet();
            return new ShopPurchaseResult(List.of(UUID.randomUUID()), 0, 0);
        };
        CachedShopPurchasePort port = new CachedShopPurchasePort(delegate, cache, afterCommit);

        port.purchase(userA, UUID.randomUUID());

        assertEquals(1, purchases.get());
        assertEquals("1", versionOf(SocialCacheKeys.transactionsVersionKey(userA)));
        assertEquals("0", versionOf(SocialCacheKeys.transactionsVersionKey(userB)));
        assertFalse(cache.contains(SocialCacheKeys.transactionsKey(userA, "0", 0, 10, "")));
    }

    private static final class FakeFriendRepository implements FriendRepository {
        private final AtomicInteger saveCalls = new AtomicInteger();
        private final AtomicInteger getFriendsCalls = new AtomicInteger();

        @Override public void save(Friend friend) { saveCalls.incrementAndGet(); }
        @Override public PageResult<Friend> getFriends(UUID userId, FriendsPage page) {
            getFriendsCalls.incrementAndGet();
            return PageResult.of(List.of(), 0, 0, 10);
        }
        @Override public List<Friend> getPendingRequests(UUID userId) { return List.of(); }
        @Override public List<Friend> getSentPendingRequests(UUID userId) { return List.of(); }
        @Override public Optional<Friend> find(UUID userId1, UUID userId2) { return Optional.empty(); }
    }

    private static final class FakeTicketRepository implements TicketRepository {
        private final AtomicInteger saveCalls = new AtomicInteger();

        @Override public void save(Ticket ticket) { saveCalls.incrementAndGet(); }
        @Override public Optional<TicketDetails> findDetailsById(UUID ticketId) { return Optional.empty(); }
        @Override public PageResult<TicketDetails> findUserTickets(UUID userId, TicketsPage page) { return null; }
        @Override public PageResult<TicketDetails> findTickets(TicketFilter filter, TicketsPage page) { return null; }
        @Override public PageResult<TicketDetails> findByUsername(String username, TicketsPage page) { return null; }
        @Override public Optional<Ticket> findById(UUID ticketId) { return Optional.empty(); }
    }

    private static final class FakeTransactionRepository implements TransactionRepository {
        private final AtomicInteger getByUserIdCalls = new AtomicInteger();

        @Override public Transaction save(Transaction transaction) { return transaction; }
        @Override public Optional<TransactionDetails> find(UUID id) { return Optional.empty(); }
        @Override public PageResult<TransactionDetails> get(TransactionsPage page) { return null; }
        @Override public PageResult<TransactionDetails> getByUserId(UUID userId, TransactionsPage page) {
            getByUserIdCalls.incrementAndGet();
            return null;
        }
        @Override public boolean existsOfferPurchase(UUID userId, UUID referenceId) { return false; }
    }
}
