package org.example.routes;

import org.example.router.BaseRoute;
import org.example.router.RequestRoutingResponse;

import java.util.Map;

public class HealthRoute extends BaseRoute {

    @Override
    public RequestRoutingResponse handle(String method, String uri, String body, Map<String, String> reqParamMap) {
        if (!"GET".equalsIgnoreCase(method)) {
            return RequestRoutingResponse.methodNotAllowed(method);
        }
        return RequestRoutingResponse.success(Map.of("status","up"));
    }
}
