package org.example.routes;

import org.example.router.BaseRoute;
import org.example.router.RequestRoutingResponse;
import org.example.service.UserService;

import java.util.Map;

public class UsersRoute extends BaseRoute {

    private final UserService userService = new UserService();

    @Override
    public boolean isAuthNeeded() {
        return true;
    }

    @Override
    public RequestRoutingResponse handle(String method, String uri, String body, Map<String, String> reqParamMap) {
        if (!"GET".equalsIgnoreCase(method)) {
            return RequestRoutingResponse.methodNotAllowed(method);
        }
        return RequestRoutingResponse.success(Map.of(
                "requestedBy", getAuthInfo().getName(),
                "users", userService.listUsers()));
    }
}
