package com.letraaletra.api.features.admin.application.port;

import java.util.Map;

public interface AdminSessionHandle {

    String getId();

    Map<String, Object> getAttributes();

    boolean isOpen();

    void sendText(String text);

    void close();
}
