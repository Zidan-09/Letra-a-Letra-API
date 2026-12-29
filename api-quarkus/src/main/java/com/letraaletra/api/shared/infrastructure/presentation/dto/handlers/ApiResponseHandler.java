package com.letraaletra.api.shared.infrastructure.presentation.dto.handlers;

import com.letraaletra.api.shared.infrastructure.presentation.dto.response.SuccessResponse;
import jakarta.ws.rs.core.Response;

/** Port Quarkus do ApiResponseHandler Spring: envelope {success:true,data}. */
public final class ApiResponseHandler {

    private ApiResponseHandler() {
    }

    public static <T> Response success(T data, int status) {
        return Response.status(status)
                .entity(new SuccessResponse<>(true, data))
                .build();
    }

    public static <T> Response success(T data) {
        return success(data, Response.Status.OK.getStatusCode());
    }

    /** Use cases Void: Spring devolve 204 com corpo suprimido pelo container. */
    public static Response noContent() {
        return Response.noContent().build();
    }
}
