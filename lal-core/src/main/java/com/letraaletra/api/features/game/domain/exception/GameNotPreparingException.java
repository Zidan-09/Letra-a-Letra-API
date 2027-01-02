package com.letraaletra.api.features.game.domain.exception;

import com.letraaletra.api.features.game.domain.GameMessages;
import com.letraaletra.api.shared.domain.exception.ConflictDomainException;

public class GameNotPreparingException extends ConflictDomainException {
    public GameNotPreparingException() {
        super(GameMessages.GAME_NOT_PREPARING);
    }
}
