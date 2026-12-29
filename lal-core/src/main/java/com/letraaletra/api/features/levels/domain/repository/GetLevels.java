package com.letraaletra.api.features.levels.domain.repository;

import com.letraaletra.api.features.levels.domain.Level;
import com.letraaletra.api.features.levels.domain.LevelsPage;
import com.letraaletra.api.shared.domain.pagination.PageResult;

public interface GetLevels {
    PageResult<Level> get(LevelsPage page);
}
