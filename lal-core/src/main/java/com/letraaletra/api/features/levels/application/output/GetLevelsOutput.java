package com.letraaletra.api.features.levels.application.output;

import com.letraaletra.api.features.levels.domain.Level;
import com.letraaletra.api.shared.domain.pagination.PageResult;

import java.util.List;

public record GetLevelsOutput(
        PageResult<Level> levels
) {
}
