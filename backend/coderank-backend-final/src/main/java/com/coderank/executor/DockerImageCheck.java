package com.coderank.executor;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * On start-up, warn (once) if an execution image is missing locally.
 * A missing image would otherwise be downloaded in the middle of a user's run.
 */
@Component
public class DockerImageCheck {

    private static final Logger logger = LoggerFactory.getLogger(DockerImageCheck.class);

    private final List<AbstractDockerExecutor> executors;

    public DockerImageCheck(JavaExecutor java, PythonExecutor python, JavaScriptExecutor node) {
        this.executors = List.of(java, python, node);
    }

    @EventListener(ApplicationReadyEvent.class)
    public void check() {
        for (AbstractDockerExecutor executor : executors) {
            String image = executor.getDockerImage();
            try {
                Process p = new ProcessBuilder("docker", "image", "inspect", image)
                        .redirectErrorStream(true).start();
                p.getInputStream().readAllBytes();
                if (!p.waitFor(10, TimeUnit.SECONDS) || p.exitValue() != 0) {
                    logger.warn("Docker image '{}' is NOT available locally. Run docker/build-images.sh "
                            + "(or build-images.bat) once, otherwise the first run will be slow or fail.", image);
                } else {
                    logger.info("Docker image ready: {}", image);
                }
            } catch (Exception e) {
                logger.warn("Could not check Docker image '{}': {} (is Docker running?)", image, e.getMessage());
                return;
            }
        }
    }
}
