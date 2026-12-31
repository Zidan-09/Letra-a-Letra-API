package com.letraaletra.api.features.user.domain.repository;

public interface UserRepository extends
        SaveUser,
        FindUser,
        CheckIfExists,
        LinkUserIdentity,
        CountUsers,
        GetUsers,
        SearchUser
{}
