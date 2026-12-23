package com.coderank.websocket;

import com.coderank.dto.Dtos.CodeRequest;
import com.coderank.executor.AbstractDockerExecutor;
import com.coderank.executor.CodeExecutor;
import com.coderank.factory.ExecutorFactory;
import com.coderank.service.ExecutionService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;

/**
 * Message protocol (JSON text frames)
 *
 *  client → server
 *    {"type":"start","language":"java","code":"..."}
 *    {"type":"stdin","data":"Prajwal\n"}
 *    {"type":"stop"}
 *
 *  server → client
 *    {"type":"started","executionId":"..."}
 *    {"type":"stdout","data":"..."}      (progressive chunks)
 *    {"type":"stderr","data":"..."}
 *    {"type":"exit","status":"SUCCESS|COMPILATION_ERROR|RUNTIME_ERROR|TIMEOUT|SYSTEM_ERROR",
 *                    "stopped":false,"exitCode":0,"message":"...","executionTime":"0.84s"}
 *    {"type":"error","message":"..."}    (protocol / capacity problems)
 */
@Component
public class ExecutionWebSocketHandler extends TextWebSocketHandler {

    private static final Logger logger = LoggerFactory.getLogger(ExecutionWebSocketHandler.class);

    private final ExecutorFactory executorFactory;
    private final ExecutionService executionService;
    private final ObjectMapper mapper;

    /** socket id → the socket wrapper (thread-safe sends) */
    private final Map<String, WebSocketSession> sockets = new ConcurrentHashMap<>();
    /** socket id → the run currently active on it (one run per socket) */
    private final Map<String, InteractiveExecution> runs = new ConcurrentHashMap<>();

    private final ExecutorService pool = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "coderank-exec");
        t.setDaemon(true);
        return t;
    });
    private final Semaphore slots;
    private final InteractiveExecution.Limits limits;

    public ExecutionWebSocketHandler(
            ExecutorFactory executorFactory,
            ExecutionService executionService,
            ObjectMapper mapper,
            @Value("${app.execution.interactive.max-concurrent:10}") int maxConcurrent,
            @Value("${app.execution.interactive.max-runtime-seconds:120}") long maxRuntime,
            @Value("${app.execution.interactive.idle-timeout-seconds:60}") long idleTimeout,
            @Value("${app.execution.interactive.max-output-bytes:1048576}") long maxOutput) {
        this.executorFactory = executorFactory;
        this.executionService = executionService;
        this.mapper = mapper;
        this.slots = new Semaphore(maxConcurrent);
        this.limits = new InteractiveExecution.Limits(maxRuntime, idleTimeout, maxOutput);
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        // 10s send limit / 512KB buffer: a stalled browser cannot block our reader threads forever
        sockets.put(session.getId(), new ConcurrentWebSocketSessionDecorator(session, 10_000, 512 * 1024));
    }

    @Override
    protected void handleTextMessage(WebSocketSession raw, TextMessage message) throws Exception {
        WebSocketSession session = sockets.get(raw.getId());
        if (session == null) {
            return;
        }
        JsonNode json;
        try {
            json = mapper.readTree(message.getPayload());
        } catch (Exception e) {
            sendError(session, "Invalid message.");
            return;
        }
        String type = json.path("type").asText("");

        switch (type) {
            case "start" -> start(raw, session, json);
            case "stdin" -> {
                InteractiveExecution run = runs.get(raw.getId());
                if (run != null) {
                    run.writeStdin(json.path("data").asText(""));
                }
            }
            case "stop" -> {
                InteractiveExecution run = runs.get(raw.getId());
                if (run != null) {
                    run.stop();
                }
            }
            default -> sendError(session, "Unknown message type: " + type);
        }
    }

    private void start(WebSocketSession raw, WebSocketSession session, JsonNode json) {
        if (runs.containsKey(raw.getId())) {
            sendError(session, "A program is already running. Stop it first.");
            return;
        }
        String language = json.path("language").asText("");
        String code = json.path("code").asText("");
        if (language.isBlank() || code.isBlank()) {
            sendError(session, "Language and code are required.");
            return;
        }

        CodeExecutor executor;
        try {
            executor = executorFactory.getExecutor(language);
        } catch (Exception e) {
            sendError(session, "Unsupported language: " + language);
            return;
        }
        if (!(executor instanceof AbstractDockerExecutor dockerExecutor)) {
            sendError(session, "Interactive execution is not supported for " + language);
            return;
        }
        if (!slots.tryAcquire()) {
            sendError(session, "Server is busy running other programs. Please try again in a moment.");
            return;
        }

        String username = (String) raw.getAttributes().get(JwtHandshakeInterceptor.USERNAME_ATTR);
        String executionId = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        String socketId = raw.getId();

        InteractiveExecution run = new InteractiveExecution(
                executionId, username, language, code, dockerExecutor, session,
                executionService, mapper, pool, limits,
                () -> {
                    runs.remove(socketId);
                    slots.release();
                });
        runs.put(socketId, run);
        logger.info("Starting interactive {} run {} for {}", language, executionId, username);
        try {
            pool.submit(run);
        } catch (RuntimeException e) {
            runs.remove(socketId);
            slots.release();
            sendError(session, "Could not start execution.");
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession raw, CloseStatus status) {
        sockets.remove(raw.getId());
        InteractiveExecution run = runs.get(raw.getId());
        if (run != null) {
            run.stop();     // user closed the tab / navigated away: never leave a container running
        }
    }

    @Override
    public void handleTransportError(WebSocketSession raw, Throwable exception) {
        logger.debug("WebSocket transport error: {}", exception.getMessage());
    }

    private void sendError(WebSocketSession session, String text) {
        try {
            session.sendMessage(new TextMessage(mapper.writeValueAsString(
                    Map.of("type", "error", "message", text))));
        } catch (Exception ignored) {
            // socket gone
        }
    }

    @PreDestroy
    void shutdown() {
        runs.values().forEach(InteractiveExecution::stop);
        pool.shutdownNow();
    }
}
