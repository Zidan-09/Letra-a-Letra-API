package com.letraaletra.api.features.user.domain.exception;

import com.letraaletra.api.features.user.domain.UserMessages;
import com.letraaletra.api.shared.domain.exception.ConflictDomainException;

public class AccountNotGuestException extends ConflictDomainException {
    public AccountNotGuestException() {
        super(UserMessages.ACCOUNT_NOT_GUEST);
    }
}
