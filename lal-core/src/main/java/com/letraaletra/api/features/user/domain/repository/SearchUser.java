package com.letraaletra.api.features.user.domain.repository;

import com.letraaletra.api.features.user.domain.User;
import com.letraaletra.api.features.user.domain.UsersPage;
import com.letraaletra.api.shared.domain.pagination.PageResult;

public interface SearchUser {
    PageResult<User> search(String search, UsersPage page);
}
