package com.letraaletra.api.features.friend.application.usecase;

import com.letraaletra.api.features.friend.application.input.GetFriendListInput;
import com.letraaletra.api.features.friend.application.output.GetFriendListOutput;
import com.letraaletra.api.features.friend.domain.Friend;
import com.letraaletra.api.features.friend.domain.FriendsPage;
import com.letraaletra.api.features.friend.domain.repository.FriendRepository;
import com.letraaletra.api.features.friend.domain.FriendStatus;
import com.letraaletra.api.features.user.domain.User;
import com.letraaletra.api.features.user.domain.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import org.springframework.data.domain.PageRequest;
import com.letraaletra.api.shared.domain.pagination.SortDirection;
import com.letraaletra.api.shared.domain.pagination.SortSpec;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GetFriendListUseCaseTest {
    @Mock
    private FriendRepository repository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private com.letraaletra.api.features.user.application.port.UserEquippedItemsProvider equippedItemsProvider;

    @InjectMocks
    private GetFriendListUseCase useCase;

    @Captor
    private ArgumentCaptor<FriendsPage> pageCaptor;

    private UUID userId;
    private GetFriendListInput input;

    @BeforeEach
    void setup() {
        userId = UUID.randomUUID();
        input = new GetFriendListInput(userId, 1, 10, SortSpec.by("requestDate"));
        org.mockito.Mockito.lenient().when(equippedItemsProvider.equippedFor(any())).thenReturn(java.util.Map.of());
    }

    @Test
    @DisplayName("should get friends page correctly")
    void getFriends() {
        PageResult<Friend> page = PageResult.of(List.of(), 0, 0, 20);
        when(repository.getFriends(eq(userId), any(FriendsPage.class)))
                .thenReturn(page);

        GetFriendListOutput output = useCase.execute(input);

        assertNotNull(output);
        assertEquals(page, output.friends());

        verify(repository).getFriends(eq(userId), pageCaptor.capture());
        assertEquals(1, pageCaptor.getValue().page());
        assertEquals(10, pageCaptor.getValue().size());
    }

    @Test
    @DisplayName("should delegate pagination to the repository")
    void getFriends_ShouldPassThroughPageable() {        GetFriendListInput pagedInput = new GetFriendListInput(
                userId,
                0,
                20,
                SortSpec.by("requestDate")
        );

        when(repository.getFriends(eq(userId), any(FriendsPage.class)))
                .thenReturn(PageResult.of(List.of(), 0, 0, 20));

        GetFriendListOutput output = useCase.execute(pagedInput);

        assertNotNull(output);
        verify(repository).getFriends(eq(userId), pageCaptor.capture());
        assertEquals(0, pageCaptor.getValue().page());
        assertEquals(20, pageCaptor.getValue().size());
    }

    @Test
    @DisplayName("should batch load counterpart users in a single call")
    void getFriends_ShouldEnrichWithUsers() {
        UUID friendId = UUID.randomUUID();
        Friend friendship = Friend.restore(userId, friendId, FriendStatus.ACCEPT, java.time.LocalDateTime.now());
        PageResult<Friend> page = new PageResult<>(List.of(friendship), 1, 0, 1, SortSpec.unsorted());
        when(repository.getFriends(eq(userId), any(FriendsPage.class)))
                .thenReturn(page);

        User friendUser = org.mockito.Mockito.mock(User.class);
        when(friendUser.getUserId()).thenReturn(friendId);
        when(userRepository.findUsersById(List.of(friendId)))
                .thenReturn(List.of(friendUser));

        GetFriendListOutput output = useCase.execute(input);

        assertNotNull(output);
        assertEquals(friendUser, output.users().get(friendId));
        verify(userRepository, org.mockito.Mockito.times(1)).findUsersById(List.of(friendId));
    }

    @Test
    @DisplayName("should not query users when the page is empty")
    void getFriends_ShouldSkipUserLookupWhenEmpty() {
        when(repository.getFriends(eq(userId), any(FriendsPage.class)))
                .thenReturn(PageResult.of(List.of(), 0, 0, 20));

        GetFriendListOutput output = useCase.execute(input);

        assertNotNull(output);
        assertTrue(output.users().isEmpty());
        verify(userRepository, org.mockito.Mockito.never()).findUsersById(any());
    }
}
