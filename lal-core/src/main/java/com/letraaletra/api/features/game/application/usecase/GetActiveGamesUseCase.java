package com.letraaletra.api.features.game.application.usecase;

import com.letraaletra.api.shared.domain.security.PermissionAction;
import com.letraaletra.api.shared.domain.security.PermissionKey;
import com.letraaletra.api.features.game.application.input.GetActiveGamesInput;
import com.letraaletra.api.features.game.application.output.GetActiveGamesOutput;
import com.letraaletra.api.features.game.application.port.GameQueryService;
import com.letraaletra.api.features.game.domain.Game;
import com.letraaletra.api.shared.application.port.AdminChecker;
import com.letraaletra.api.shared.application.usecase.UseCase;
import com.letraaletra.api.shared.domain.pagination.PageResult;

public class GetActiveGamesUseCase implements UseCase<GetActiveGamesInput, GetActiveGamesOutput> {
    private final GameQueryService gameQueryService;
    private final AdminChecker adminChecker;

    public GetActiveGamesUseCase(
            GameQueryService gameQueryService,
            AdminChecker adminChecker
    ) {
        this.gameQueryService = gameQueryService;
        this.adminChecker = adminChecker;
    }

    @Override
    public GetActiveGamesOutput execute(GetActiveGamesInput input) {
        adminChecker.check(input.principal(), PermissionKey.GAME, PermissionAction.VIEW);

        PageResult<Game> games = gameQueryService
                .getAllActiveGames(input);

        return new GetActiveGamesOutput(games);
    }
}
