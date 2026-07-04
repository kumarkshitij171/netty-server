package org.example.routes;

import org.example.dto.RegisterRequest;
import org.example.exception.DuplicateEmailException;
import org.example.router.BaseRoute;
import org.example.router.RequestRoutingResponse;
import org.example.service.UserService;
import org.example.utils.JsonUtil;

import java.util.Map;

public class RegisterRoute extends BaseRoute {

    private final UserService userService = new UserService();

    @Override
    public RequestRoutingResponse handle(String method, String uri, String body, Map<String, String> reqParamMap) {
        if (!"POST".equalsIgnoreCase(method)) {
            return RequestRoutingResponse.methodNotAllowed(method);
        }
        if (body == null || body.isBlank()) {
            return RequestRoutingResponse.badRequest("request body is required");
        }

        RegisterRequest request = JsonUtil.fromJson(body, RegisterRequest.class);
        if (isBlank(request.name()) || isBlank(request.email()) || isBlank(request.password())) {
            return RequestRoutingResponse.badRequest("name, email and password are required");
        }

        try {
            return RequestRoutingResponse.created(userService.register(request));
        } catch (DuplicateEmailException e) {
            return RequestRoutingResponse.conflict("email already registered");
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
