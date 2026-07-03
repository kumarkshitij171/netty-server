package org.example.router;

import org.example.auth.AuthInfo;

import java.util.Map;


public interface RequestRoute {
    RequestRoutingResponse handle(String method, String uri, String body, Map<String, String> reqParamMap) throws Exception;

    default boolean isAuthNeeded() {
        return false;
    }

    default void setAuthInfo(AuthInfo authInfo) {}

    default AuthInfo getAuthInfo() {
        return null;
    }
}
