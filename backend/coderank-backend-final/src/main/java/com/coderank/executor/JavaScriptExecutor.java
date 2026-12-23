package com.coderank.executor;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class JavaScriptExecutor extends AbstractDockerExecutor {

    /** Image name is configurable; it is reused from the local Docker cache (never pulled per run). */
    @Value("${app.execution.image.node:node:20-alpine}")
    private String image;

    @Override
    public String getDockerImage() {
        return image;
    }

    @Override
    protected String getFileName() {
        return "solution.js";
    }

    @Override
    protected String getRunScript() {
        return "exec node solution.js";
    }
}
