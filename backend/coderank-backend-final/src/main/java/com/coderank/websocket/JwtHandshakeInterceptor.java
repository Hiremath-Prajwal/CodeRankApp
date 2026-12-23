package com.coderank.websocket;

import com.coderank.util.JwtUtil;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.Map;

/**
 * Browsers cannot set an Authorization header on a WebSocket, so the same JWT
 * the REST API uses is passed as ?token=... and validated here before the
 * connection is upgraded. Invalid/missing token => 401, no socket is opened.
 */
@Component
public class JwtHandshakeInterceptor implements HandshakeInterceptor {

    public static final String USERNAME_ATTR = "username";

    private final JwtUtil jwtUtil;

    public JwtHandshakeInterceptor(JwtUtil jwtUtil) {
        this.jwtUtil = jwtUtil;
    }

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                   WebSocketHandler wsHandler, Map<String, Object> attributes) {
        String token = UriComponentsBuilder.fromUri(request.getURI()).build()
                .getQueryParams().getFirst("token");
        try {
            if (token != null && jwtUtil.validateToken(token)) {
                attributes.put(USERNAME_ATTR, jwtUtil.extractUsername(token));
                return true;
            }
        } catch (Exception ignored) {
            // fall through to 401
        }
        response.setStatusCode(HttpStatus.UNAUTHORIZED);
        return false;
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                               WebSocketHandler wsHandler, Exception exception) {
        // nothing to do
    }
}
