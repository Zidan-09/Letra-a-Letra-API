package com.letraaletra.api.features.levels.infrastructure.presentation.mapper;

import com.letraaletra.api.features.levels.application.input.GetLevelsInput;
import com.letraaletra.api.features.levels.application.output.GetLevelsOutput;
import com.letraaletra.api.features.levels.domain.Level;
import com.letraaletra.api.features.levels.infrastructure.presentation.dto.response.level.LevelResponse;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.shared.infrastructure.presentation.PageQuery;
import com.letraaletra.api.shared.infrastructure.presentation.dto.response.PageResponse;

public class GetLevelsMapper {

    public static GetLevelsInput toInput(PageQuery.Sanitized pages) {
        return new GetLevelsInput(
                pages.page(),
                pages.size(),
                pages.sort()
        );
    }

    public static PageResponse<LevelResponse> toResponse(GetLevelsOutput output) {
        PageResult<Level> page = output.levels();

        return new PageResponse<>(
                page.getContent().stream()
                        .map(LevelResponseMapper::toResponse)
                        .toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.isFirst(),
                page.isLast()
        );
    }
}
