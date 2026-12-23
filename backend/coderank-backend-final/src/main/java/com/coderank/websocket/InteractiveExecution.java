package com.coderank.websocket;

import com.coderank.enums.ExecutionStatus;
import com.coderank.executor.AbstractDockerExecutor;
import com.coderank.service.ExecutionService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * One live run of a user's program inside Docker.
 *
 *   browser ──stdin──▶ WebSocket ──▶ process.stdin ──▶ [docker run -i ...]
 *   browser ◀─chunks── WebSocket ◀── stdout/stderr reader threads ◀──┘
 *
 * Threads per run: 1 "waiter" (this Runnable) + 2 reader threads (stdout, stderr).
 * Stdin writes happen on the WebSocket thread. Nothing ever blocks on a full pipe.
 */
public class InteractiveExecution implements Runnable {

    private static final Logger logger = LoggerFactory.getLogger(InteractiveExecution.class);
    private static final int HISTORY_TEXT_LIMIT = 20_000;

    /** Limits taken from application.properties. */
    public record Limits(long maxRuntimeSeconds, long idleTimeoutSeconds, long maxOutputBytes) {}

    private final String executionId;
    private final String username;
    private final String language;
    private final String code;
    private final AbstractDockerExecutor executor;
    private final WebSocketSession socket;          // already thread-safe decorated
    private final ExecutionService executionService;
    private final ObjectMapper mapper;
    private final ExecutorService pool;
    private final Limits limits;
    private final Runnable onFinished;

    private final String containerName;
    private volatile Process process;
    private volatile boolean stopRequested;
    private volatile boolean timedOut;
    private volatile String killReason;
    private volatile long lastActivity = System.currentTimeMillis();
    private final AtomicLong outputBytes = new AtomicLong();
    private final StringBuilder stdoutLog = new StringBuilder();
    private final StringBuilder stderrLog = new StringBuilder();

    public InteractiveExecution(String executionId, String username, String language, String code,
                                AbstractDockerExecutor executor, WebSocketSession socket,
                                ExecutionService executionService, ObjectMapper mapper,
                                ExecutorService pool, Limits limits, Runnable onFinished) {
        this.executionId = executionId;
        this.username = username;
        this.language = language;
        this.code = code;
        this.executor = executor;
        this.socket = socket;
        this.executionService = executionService;
        this.mapper = mapper;
        this.pool = pool;
        this.limits = limits;
        this.onFinished = onFinished;
        this.containerName = "coderank-" + executionId;
    }

    public String getExecutionId() { return executionId; }

    // ── Controls called from the WebSocket thread ─────────────

    /** Forward one chunk of user input (normally "line\n") to the running program. */
    public void writeStdin(String data) {
        Process p = process;
        if (p == null || !p.isAlive() || data == null) {
            return;
        }
        lastActivity = System.currentTimeMillis();
        try {
            OutputStream os = p.getOutputStream();
            synchronized (this) {
                os.write(data.getBytes(StandardCharsets.UTF_8));
                os.flush();
            }
        } catch (IOException e) {
            logger.debug("[{}] stdin closed: {}", executionId, e.getMessage());
        }
    }

    /** Stop button / socket closed: terminate THIS run only (by its unique container name). */
    public void stop() {
        stopRequested = true;
        terminate();
    }

    private void terminate() {
        Process p = process;
        executor.killContainer(containerName);
        if (p != null) {
            p.destroyForcibly();
        }
    }

    // ── Main lifecycle ────────────────────────────────────────

    @Override
    public void run() {
        long start = System.currentTimeMillis();
        Path workspace = null;
        ExecutionStatus status = ExecutionStatus.SYSTEM_ERROR;
        String message = null;
        int exitCode = -1;

        try {
            workspace = executor.prepareWorkspace(code);
            List<String> cmd = executor.buildInteractiveCommand(workspace, containerName);
            process = new ProcessBuilder(cmd).start();
            if (stopRequested) {          // Stop clicked before the process existed
                terminate();
            }
            send(Map.of("type", "started", "executionId", executionId));

            Future<?> outReader = pool.submit(() -> pump(process.getInputStream(), "stdout", stdoutLog));
            Future<?> errReader = pool.submit(() -> pump(process.getErrorStream(), "stderr", stderrLog));

            // Wait for exit while enforcing the three limits.
            while (!process.waitFor(300, TimeUnit.MILLISECONDS)) {
                long now = System.currentTimeMillis();
                if (!stopRequested && killReason == null) {
                    if (now - start > limits.maxRuntimeSeconds() * 1000) {
                        timedOut = true;
                        killReason = "Execution timed out after " + limits.maxRuntimeSeconds() + " seconds.";
                    } else if (now - lastActivity > limits.idleTimeoutSeconds() * 1000) {
                        timedOut = true;
                        killReason = "Execution timed out: no input or output for "
                                + limits.idleTimeoutSeconds() + " seconds.";
                    }
                    if (killReason != null) {
                        terminate();
                    }
                }
            }
            exitCode = process.exitValue();
            outReader.get(3, TimeUnit.SECONDS);       // let the final output chunk arrive
            errReader.get(3, TimeUnit.SECONDS);

            // Decide the final status
            if (stopRequested) {
                status = ExecutionStatus.RUNTIME_ERROR;
                message = "Execution stopped.";
            } else if (timedOut) {
                status = ExecutionStatus.TIMEOUT;
                message = killReason;
            } else if (killReason != null) {
                status = ExecutionStatus.RUNTIME_ERROR;
                message = killReason;
            } else if (exitCode == 0) {
                status = ExecutionStatus.SUCCESS;
                message = "Execution completed successfully.";
            } else if (exitCode == AbstractDockerExecutor.COMPILE_FAILED_EXIT_CODE) {
                status = ExecutionStatus.COMPILATION_ERROR;
                message = "Compilation failed.";
            } else if (exitCode == 125 || exitCode == 126 || exitCode == 127) {
                status = ExecutionStatus.SYSTEM_ERROR;
                message = "Docker could not start the container (exit code " + exitCode
                        + "). Is Docker running and is the image available locally?";
            } else if (exitCode == 137) {
                status = ExecutionStatus.RUNTIME_ERROR;
                message = "Program was killed (exit code 137) — probably out of memory.";
            } else {
                status = ExecutionStatus.RUNTIME_ERROR;
                message = "Program exited with error (exit code " + exitCode + ").";
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            terminate();
            message = "Execution interrupted.";
        } catch (Exception e) {
            logger.error("[{}] execution failed", executionId, e);
            terminate();
            message = "System error: " + e.getMessage();
        } finally {
            String elapsed = String.format("%.2fs", (System.currentTimeMillis() - start) / 1000.0);
            Map<String, Object> exit = new LinkedHashMap<>();
            exit.put("type", "exit");
            exit.put("status", status.name());
            exit.put("stopped", stopRequested);
            exit.put("exitCode", exitCode);
            exit.put("message", message);
            exit.put("executionTime", elapsed);
            send(exit);

            persist(status, message, elapsed);
            executor.cleanupWorkspace(workspace);       // temp files
            executor.killContainer(containerName);      // no-op if --rm already removed it
            onFinished.run();                           // free the concurrency slot
        }
    }

    /** Reads a stream and forwards each chunk the moment it arrives (no line buffering). */
    private void pump(InputStream in, String type, StringBuilder log) {
        char[] buf = new char[2048];
        try (InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            int n;
            while ((n = reader.read(buf)) != -1) {
                String chunk = new String(buf, 0, n);
                lastActivity = System.currentTimeMillis();
                if (log.length() < HISTORY_TEXT_LIMIT) {
                    synchronized (log) { log.append(chunk); }
                }
                if (outputBytes.addAndGet(n) > limits.maxOutputBytes()) {
                    if (killReason == null) {
                        killReason = "Output limit exceeded (" + limits.maxOutputBytes() / 1024 + " KB). Program stopped.";
                        terminate();
                    }
                    continue;     // keep draining, stop forwarding
                }
                send(Map.of("type", type, "data", chunk));
            }
        } catch (IOException ignored) {
            // stream closed because the process was killed
        }
    }

    private void persist(ExecutionStatus status, String message, String elapsed) {
        try {
            String err;
            synchronized (stderrLog) { err = stderrLog.toString(); }
            if (status != ExecutionStatus.SUCCESS && message != null) {
                err = err.isEmpty() ? message : err + "\n" + message;
            }
            String out;
            synchronized (stdoutLog) { out = stdoutLog.toString(); }
            executionService.saveInteractiveResult(username, language, code,
                    cut(out), cut(err), status, elapsed);
        } catch (Exception e) {
            logger.warn("[{}] could not save history: {}", executionId, e.getMessage());
        }
    }

    private static String cut(String s) {
        return s.length() > HISTORY_TEXT_LIMIT ? s.substring(0, HISTORY_TEXT_LIMIT) : s;
    }

    private void send(Map<String, ?> payload) {
        try {
            if (socket.isOpen()) {
                socket.sendMessage(new TextMessage(mapper.writeValueAsString(payload)));
            }
        } catch (Exception e) {
            logger.debug("[{}] send failed: {}", executionId, e.getMessage());
        }
    }
}
