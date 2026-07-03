package org.example.routes;

import org.example.router.BaseRoute;
import org.example.router.RequestRoutingResponse;
import org.example.utils.JsonUtil;

import java.util.Map;


public class UnknownRoute extends BaseRoute {

    @Override
    public RequestRoutingResponse handle(String method, String uri, String body, Map<String, String> reqParamMap) {
        return new RequestRoutingResponse(404, JsonUtil.map(
                "error", "not found",
                "path", uri,
                "method", method));
    }
}
