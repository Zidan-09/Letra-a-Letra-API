package com.letraaletra.api.features.game.infrastructure.websocket.assembler;

import com.letraaletra.api.features.game.application.output.HandledGameOver;
import com.letraaletra.api.features.game.domain.Game;
import com.letraaletra.api.features.game.domain.GameOver;
import com.letraaletra.api.features.game.domain.GameType;
import com.letraaletra.api.features.game.infrastructure.presentation.mapper.game.GameOverMapper;
import com.letraaletra.api.features.inventory.domain.UserItem;
import com.letraaletra.api.features.inventory.domain.repository.InventoryRepository;
import com.letraaletra.api.features.items.domain.equippable.EquippableContext;
import com.letraaletra.api.features.items.domain.repository.ItemRepository;
import com.letraaletra.api.features.participant.domain.EquippedCosmetic;
import com.letraaletra.api.features.participant.domain.Participant;
import com.letraaletra.api.features.ranking.infrastructure.presentation.dto.response.RankedMatchResult;
import com.letraaletra.api.features.ranking.infrastructure.presentation.mapper.RankingMatchResultMapper;
import com.letraaletra.api.features.ranking.infrastructure.presentation.mapper.RankingOverResultMapper;
import com.letraaletra.api.features.user.domain.User;
import com.letraaletra.api.features.user.domain.exception.UserNotFoundException;
import com.letraaletra.api.features.user.domain.repository.UserRepository;
import com.letraaletra.api.shared.infrastructure.presentation.dto.response.WsResponse;
import com.letraaletra.api.shared.infrastructure.websocket.WsConnectionRegistry;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.List;
import java.util.UUID;

/** Port Quarkus (Fase 7, onda 5) do {@code GameResponseAssemblerService} Spring (bean CDI direto). */
@ApplicationScoped
public class GameResponseAssemblerService implements GameResponseAssembler {

    @Inject
    UserRepository userRepository;

    @Inject
    WsConnectionRegistry connectionRegistry;

    @Inject
    InventoryRepository inventoryRepository;

    @Inject
    ItemRepository itemRepository;

    @Override
    public WsResponse assembleGameOver(Game game, GameOver gameOver, HandledGameOver handledGameOver) {
        User winner = userRepository.find(gameOver.winner().getUserId())
                .orElseThrow(UserNotFoundException::new);

        User loser = userRepository.find(gameOver.loser().getUserId())
                .orElseThrow(UserNotFoundException::new);

        String winnerSessionId = connectionRegistry.findByUserId(winner.getUserId())
                .map(c -> c.id()).orElse("");
        String loserSessionId = connectionRegistry.findByUserId(loser.getUserId())
                .map(c -> c.id()).orElse("");

        Participant winnerParticipant = Participant.create(
                winner,
                winnerSessionId,
                equippedItems(winner.getUserId())
        );

        Participant loserParticipant = Participant.create(
                loser,
                loserSessionId,
                equippedItems(loser.getUserId())
        );

        if (game.getGameType().equals(GameType.RANKING)) {
            RankedMatchResult winnerResult = RankingMatchResultMapper.toResponse(
                    gameOver.winner(),
                    winnerParticipant,
                    handledGameOver.winnerPoints().orElseThrow()
            );

            RankedMatchResult loserResult = RankingMatchResultMapper.toResponse(
                    gameOver.loser(),
                    loserParticipant,
                    handledGameOver.loserPoints().orElseThrow()
            );

            return RankingOverResultMapper.toResponse(winnerResult, loserResult);
        }

        return GameOverMapper.toResponse(
                gameOver,
                winnerParticipant,
                loserParticipant
        );
    }

    private List<EquippedCosmetic> equippedItems(UUID userId) {
        if (inventoryRepository == null || itemRepository == null) {
            return List.of();
        }
        List<UserItem> items = inventoryRepository.findItemsByOwner(userId);
        var definitionsById = new java.util.HashMap<UUID, com.letraaletra.api.features.items.domain.Item>();
        itemRepository.findByIds(items.stream().filter(UserItem::isEquipped).map(UserItem::getItemId).toList())
                .forEach(item -> definitionsById.put(item.getId(), item));
        return EquippedCosmetic.fromProfileItemsByDefinitions(
                items,
                definitionsById,
                EquippableContext.PROFILE
        );
    }
}
