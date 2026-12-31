package com.letraaletra.api.features.user.domain.exception;

import com.letraaletra.api.features.user.domain.UserMessages;
import com.letraaletra.api.shared.domain.exception.BadRequestDomainException;

public class InvalidUserDataException extends BadRequestDomainException {
    public InvalidUserDataException() {
        super(UserMessages.INVALID_USER_DATA);
    }
}
