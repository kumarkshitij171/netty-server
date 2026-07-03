package org.example.routes;

import org.example.router.BaseRoute;
import org.example.router.RequestRoutingResponse;

import java.util.List;
import java.util.Map;

public class UsersRoute extends BaseRoute {

    @Override
    public boolean isAuthNeeded() {
        return true;
    }

    @Override
    public RequestRoutingResponse handle(String method, String uri, String body, Map<String, String> reqParamMap) {
        if (!"GET".equalsIgnoreCase(method)) {
            return RequestRoutingResponse.methodNotAllowed(method);
        }

        List<Map<String, Object>> users = List.of(
                Map.of("id", 1, "name", "Alice"),
                Map.of("id", 2, "name", "Bob"));

        return RequestRoutingResponse.success(Map.of(
                "requestedBy", getAuthInfo().getName(),
                "users", users));
    }
}
