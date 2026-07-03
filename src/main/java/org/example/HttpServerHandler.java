package org.example;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.handler.codec.http.DefaultFullHttpResponse;
import io.netty.handler.codec.http.FullHttpRequest;
import io.netty.handler.codec.http.FullHttpResponse;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpHeaderValues;
import io.netty.handler.codec.http.HttpResponseStatus;
import io.netty.handler.codec.http.HttpUtil;
import io.netty.handler.codec.http.QueryStringDecoder;
import io.netty.util.CharsetUtil;
import org.example.auth.AuthInfo;
import org.example.auth.JwtTokenValidator;
import org.example.auth.TokenValidator;
import org.example.config.AppConfig;
import org.example.router.RequestRoute;
import org.example.router.RequestRoutingContexts;
import org.example.router.RequestRoutingResponse;
import org.example.utils.JsonUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Map;

import static io.netty.handler.codec.http.HttpVersion.HTTP_1_1;

public class HttpServerHandler extends SimpleChannelInboundHandler<FullHttpRequest> {

    private static final Logger LOG = LoggerFactory.getLogger(HttpServerHandler.class);

    private final TokenValidator tokenValidator = new JwtTokenValidator();

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, FullHttpRequest request) {
        String method = request.method().name();

        // CORS preflight
        if (method.equalsIgnoreCase("OPTIONS")) {
            writeResponse(ctx, request, HttpResponseStatus.OK, "{}");
            return;
        }

        // Body is only meaningful for write methods
        String body = null;
        if (method.equalsIgnoreCase("POST") || method.equalsIgnoreCase("PUT") || method.equalsIgnoreCase("PATCH")) {
            body = request.content().toString(CharsetUtil.UTF_8);
        }

        // Strip query string, then split the path
        String uri = request.uri().split("\\?")[0];
        String[] params = uri.split("/");

        // Flatten query params to first-value-per-key
        Map<String, String> reqParamMap = new HashMap<>();
        QueryStringDecoder decoder = new QueryStringDecoder(request.uri());
        decoder.parameters().forEach((k, v) -> reqParamMap.put(k, v.get(0)));

        // params[0] is "" (leading slash); params[1] is the first path segment used for routing.
        if (params.length > 1) {
            RequestRoute route = RequestRoutingContexts.get(params[1]);  // route

            // JWT auth for protected routes; public routes (default) skip this.
            if (route.isAuthNeeded()) {
                String header = request.headers().get(AppConfig.get().getAuthHeader()); // get auth header
                String token = stripBearer(header);
                AuthInfo auth = tokenValidator.validate(token);
                if (auth == null) {
                    writeResponse(ctx, request, HttpResponseStatus.UNAUTHORIZED,
                            JsonUtil.toJson(JsonUtil.map("error", "invalid or missing auth token")));
                    return;
                }
                route.setAuthInfo(auth);
            }

            try {
                RequestRoutingResponse resp = route.handle(method, uri, body, reqParamMap); // any route will be handled
                LOG.info("{} {} -> {}", method, uri, resp.getStatus());
                writeResponse(ctx, request, HttpResponseStatus.valueOf(resp.getStatus()),
                        serialize(resp.getBody()), resp.getContentType());
            } catch (Exception e) {
                LOG.error("Error handling {} {}", method, uri, e);
                writeResponse(ctx, request, HttpResponseStatus.INTERNAL_SERVER_ERROR,
                        JsonUtil.toJson(JsonUtil.map("error", e.getMessage())));
            }
        } else {
            // Root path "/" — nothing to route.
            writeResponse(ctx, request, HttpResponseStatus.OK, "{}");
        }
    }

    private static String stripBearer(String header) {
        if (header == null) {
            return null;
        }
        String prefix = AppConfig.get().getBearerPrefix();
        if (prefix != null && !prefix.isEmpty()
                && header.regionMatches(true, 0, prefix, 0, prefix.length())) {
            return header.substring(prefix.length()).trim();
        }
        return header.trim();
    }

    private static String serialize(Object body) {
        if (body == null) {
            return "";
        }
        return body instanceof String s ? s : JsonUtil.toJson(body);
    }

    private void writeResponse(ChannelHandlerContext ctx, FullHttpRequest request, HttpResponseStatus status, String body) {
        writeResponse(ctx, request, status, body, "application/json");
    }

    private void writeResponse(ChannelHandlerContext ctx, FullHttpRequest request, HttpResponseStatus status, String body, String contentType) {
        ByteBuf content = Unpooled.copiedBuffer(body == null ? "" : body, CharsetUtil.UTF_8);
        FullHttpResponse response = new DefaultFullHttpResponse(HTTP_1_1, status, content);
        response.headers().set(HttpHeaderNames.CONTENT_TYPE, contentType);
        response.headers().setInt(HttpHeaderNames.CONTENT_LENGTH, content.readableBytes());
        response.headers().set(HttpHeaderNames.ACCESS_CONTROL_ALLOW_ORIGIN, "*");
        response.headers().set(HttpHeaderNames.ACCESS_CONTROL_ALLOW_HEADERS, "*");
        response.headers().set(HttpHeaderNames.ACCESS_CONTROL_ALLOW_METHODS, "*");

        boolean keepAlive = HttpUtil.isKeepAlive(request);
        if (keepAlive) {
            response.headers().set(HttpHeaderNames.CONNECTION, HttpHeaderValues.KEEP_ALIVE);
            ctx.writeAndFlush(response);
        } else {
            ctx.writeAndFlush(response).addListener(ChannelFutureListener.CLOSE);
        }
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        LOG.error("Pipeline error", cause);
        ctx.close();
    }
}
