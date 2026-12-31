package com.letraaletra.api.features.user.domain.exception;

import com.letraaletra.api.features.user.domain.UserMessages;
import com.letraaletra.api.shared.domain.exception.ConflictDomainException;

public class GoogleAlreadyInUseException extends ConflictDomainException {
    public GoogleAlreadyInUseException() {
        super(UserMessages.GOOGLE_ALREADY_IN_USE);
    }
}
