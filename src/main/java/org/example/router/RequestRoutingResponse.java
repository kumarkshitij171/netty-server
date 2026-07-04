package org.example.router;


import java.util.Map;

public class RequestRoutingResponse {

    private int status = 200;
    private Object body;
    private String contentType = "application/json";

    public RequestRoutingResponse(Object body) {
        this.body = body;
    }

    public RequestRoutingResponse(int status, Object body) {
        this.status = status;
        this.body = body;
    }

    public RequestRoutingResponse(int status, Object body, String contentType) {
        this(status, body);
        this.contentType = contentType;
    }

    public static RequestRoutingResponse success(Object body) {
        return new RequestRoutingResponse(body);
    }

    public static RequestRoutingResponse failure(Object body) {
        return new RequestRoutingResponse(500, body);
    }

    /** 405 for a route that does not support the given HTTP method. */
    public static RequestRoutingResponse methodNotAllowed(String method) {
        return new RequestRoutingResponse(405, Map.of("error", "method not allowed", "method", method));
    }

    public static RequestRoutingResponse created(Object body) {
        return new RequestRoutingResponse(201, body);
    }

    public static RequestRoutingResponse badRequest(String message) {
        return new RequestRoutingResponse(400, Map.of("error", message));
    }

    public static RequestRoutingResponse unauthorized(String message) {
        return new RequestRoutingResponse(401, Map.of("error", message));
    }

    public static RequestRoutingResponse conflict(String message) {
        return new RequestRoutingResponse(409, Map.of("error", message));
    }

    public int getStatus() {
        return status;
    }

    public void setStatus(int status) {
        this.status = status;
    }

    public Object getBody() {
        return body;
    }

    public void setBody(Object body) {
        this.body = body;
    }

    public String getContentType() {
        return contentType;
    }

    public void setContentType(String contentType) {
        this.contentType = contentType;
    }
}
