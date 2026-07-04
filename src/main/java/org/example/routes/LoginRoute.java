package org.example.routes;

import org.example.dto.LoginRequest;
import org.example.exception.InvalidCredentialsException;
import org.example.router.BaseRoute;
import org.example.router.RequestRoutingResponse;
import org.example.service.UserService;
import org.example.utils.JsonUtil;

import java.util.Map;

public class LoginRoute extends BaseRoute {

    private final UserService userService = new UserService();

    @Override
    public RequestRoutingResponse handle(String method, String uri, String body, Map<String, String> reqParamMap) {
        if (!"POST".equalsIgnoreCase(method)) {
            return RequestRoutingResponse.methodNotAllowed(method);
        }
        if (body == null || body.isBlank()) {
            return RequestRoutingResponse.badRequest("request body is required");
        }

        LoginRequest request = JsonUtil.fromJson(body, LoginRequest.class);
        if (isBlank(request.email()) || isBlank(request.password())) {
            return RequestRoutingResponse.badRequest("email and password are required");
        }

        try {
            return RequestRoutingResponse.success(userService.login(request));
        } catch (InvalidCredentialsException e) {
            return RequestRoutingResponse.unauthorized("invalid email or password");
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
