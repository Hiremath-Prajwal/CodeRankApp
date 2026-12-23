package com.coderank.executor;

import com.coderank.dto.Dtos.CodeRequest;
import com.coderank.dto.ExecutionResult;
import com.coderank.enums.ExecutionStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.nio.charset.StandardCharsets;

/**
 * Template Method Pattern — shared Docker lifecycle.
 * Subclasses only override the three abstract methods below.
 */
public abstract class AbstractDockerExecutor implements CodeExecutor {

    protected static final Logger logger = LoggerFactory.getLogger(AbstractDockerExecutor.class);

    @Value("${app.execution.timeout:5}")
    protected long timeout;

    @Value("${app.execution.temp-dir:/tmp/coderank}")
    protected String tempDir;

    // Resource limits (configurable in application.properties)
    @Value("${app.execution.memory:256m}")
    protected String memoryLimit;

    @Value("${app.execution.cpus:0.5}")
    protected String cpuLimit;

    @Value("${app.execution.pids-limit:128}")
    protected int pidsLimit;

    /** Exit code the shell wrapper uses to say "the compile step failed" (not a runtime failure). */
    public static final int COMPILE_FAILED_EXIT_CODE = 199;

    public abstract String getDockerImage();

    protected abstract String getFileName();

    /**
     * The shell script run INSIDE the container (language specific).
     * Compiled languages must `exit 199` if compilation fails so we can tell
     * compilation errors from runtime errors.
     */
    protected abstract String getRunScript();

    /** Extra "-e KEY=VALUE" settings for the container (optional). */
    protected List<String> getEnvironment() {
        return List.of();
    }

    /** docker run ... [-i] image sh -c script   (shared by HTTP and WebSocket paths) */
    protected List<String> buildDockerCommand(Path tempPath, String containerName, boolean keepStdinOpen) {
        List<String> cmd = new ArrayList<>(List.of("docker", "run", "--rm"));
        if (keepStdinOpen) {
            cmd.add("-i");
        }
        cmd.addAll(List.of(
                "--name", containerName,
                "--memory=" + memoryLimit,
                "--cpus=" + cpuLimit,
                "--pids-limit=" + pidsLimit,
                "--network=none",
                "-v", tempPath.toAbsolutePath() + ":/code",
                "-w", "/code"));
        for (String env : getEnvironment()) {
            cmd.add("-e");
            cmd.add(env);
        }
        cmd.add(getDockerImage());
        cmd.addAll(List.of("sh", "-c", getRunScript()));
        return cmd;
    }

    // ── Interactive (WebSocket) support ───────────────────────

    @Override
    public Path prepareWorkspace(String code) throws IOException {
        Path dir = createTempDirectory();
        writeSourceFile(dir, code);
        return dir;
    }

    @Override
    public List<String> buildInteractiveCommand(Path workspace, String containerName) {
        return buildDockerCommand(workspace, containerName, true);
    }

    public void cleanupWorkspace(Path dir) {
        if (dir != null) {
            deleteTempDirectory(dir);
        }
    }

    @Override
    public ExecutionResult execute(CodeRequest request) {
        Path execDir = null;
        long startTime = System.currentTimeMillis();

        try {
            // 1. Create isolated temp directory
            execDir = createTempDirectory();
            logger.info("Created execution dir: {}", execDir);

            // 2. Write source code to file
            writeSourceFile(execDir, request.getCode());
            logger.info("Starting {} execution", getDockerImage());

            // 3. Build docker command and start process
            String containerName = "coderank-" + execDir.getFileName();
            List<String> command = buildDockerCommand(execDir, containerName, true);
            ProcessBuilder pb = new ProcessBuilder(command);
            pb.redirectErrorStream(false);
            Process process = pb.start();

            // Feed the optional input and CLOSE stdin, so a program that reads
            // more than we gave gets EOF instead of hanging forever.
            try (java.io.OutputStream stdin = process.getOutputStream()) {
                if (request.getInput() != null && !request.getInput().isEmpty()) {
                    stdin.write(request.getInput().getBytes(StandardCharsets.UTF_8));
                }
            } catch (IOException ignored) {
                // process may already have exited
            }

            // Drain stdout/stderr on separate threads so a chatty program can
            // never fill the pipe buffer and block (deadlock) while we wait.
            java.util.concurrent.CompletableFuture<String> outFuture = java.util.concurrent.CompletableFuture
                    .supplyAsync(() -> readFully(process.getInputStream()));
            java.util.concurrent.CompletableFuture<String> errFuture = java.util.concurrent.CompletableFuture
                    .supplyAsync(() -> readFully(process.getErrorStream()));

            // 4. Wait with timeout
            boolean finished = process.waitFor(timeout, TimeUnit.SECONDS);
            long elapsed = System.currentTimeMillis() - startTime;
            String execTime = String.format("%.2fs", elapsed / 1000.0);

            if (!finished) {
                process.destroyForcibly();
                killContainer(containerName);
                logger.warn("Execution timed out after {}s", timeout);
                return ExecutionResult.builder()
                        .status(ExecutionStatus.TIMEOUT)
                        .output("")
                        .error("Execution timed out after " + timeout + " seconds")
                        .executionTime(execTime)
                        .build();
            }

            // 5. Read stdout and stderr
            String stdout = outFuture.get(5, TimeUnit.SECONDS).trim();
            String stderr = errFuture.get(5, TimeUnit.SECONDS).trim();
            int exitCode  = process.exitValue();

            logger.info("Execution finished. Exit code: {}, Time: {}", exitCode, execTime);

            if (exitCode != 0) {
                ExecutionStatus status = exitCode == COMPILE_FAILED_EXIT_CODE
                        ? ExecutionStatus.COMPILATION_ERROR
                        : ExecutionStatus.RUNTIME_ERROR;
                return ExecutionResult.builder()
                        .status(status)
                        .output(stdout)
                        .error(stderr)
                        .executionTime(execTime)
                        .build();
            }

            return ExecutionResult.builder()
                    .status(ExecutionStatus.SUCCESS)
                    .output(stdout)
                    .error(stderr)
                    .executionTime(execTime)
                    .build();

        } catch (IOException | InterruptedException | java.util.concurrent.ExecutionException
                 | java.util.concurrent.TimeoutException e) {
            logger.error("Docker execution error: {}", e.getMessage(), e);
            return ExecutionResult.builder()
                    .status(ExecutionStatus.SYSTEM_ERROR)
                    .output("")
                    .error("System error: " + e.getMessage())
                    .executionTime("0s")
                    .build();
        } finally {
            // 6. Always clean up temp directory
            if (execDir != null) {
                deleteTempDirectory(execDir);
                logger.info("Temp dir destroyed");
            }
        }
    }

    private static String readFully(java.io.InputStream in) {
        try {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "";
        }
    }

    /** Best-effort `docker kill` — destroying the CLI process alone does not stop the container. */
    public void killContainer(String containerName) {
        try {
            new ProcessBuilder("docker", "kill", containerName)
                    .redirectErrorStream(true).start().waitFor(5, TimeUnit.SECONDS);
        } catch (Exception e) {
            logger.debug("docker kill {} failed: {}", containerName, e.getMessage());
        }
    }

    protected Path createTempDirectory() throws IOException {
        File base = new File(tempDir);
        if (!base.exists()) {
            base.mkdirs();
        }
        return Files.createTempDirectory(
                base.toPath(), "exec-" + UUID.randomUUID().toString().substring(0, 8));
    }

    protected void writeSourceFile(Path dir, String code) throws IOException {
        File file = dir.resolve(getFileName()).toFile();
        try (FileWriter writer = new FileWriter(file)) {
            writer.write(code);
        }
    }

    protected void deleteTempDirectory(Path path) {
        try {
            Files.walk(path)
                    .sorted(Comparator.reverseOrder())
                    .map(Path::toFile)
                    .forEach(File::delete);
        } catch (IOException e) {
            logger.warn("Failed to clean temp directory: {}", path);
        }
    }
}
