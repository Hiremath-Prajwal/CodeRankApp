package com.coderank.executor;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class PythonExecutor extends AbstractDockerExecutor {

    @Value("${app.execution.image.python:python:3.11-slim}")
    private String image;

    @Override
    public String getDockerImage() {
        return image;
    }

    @Override
    protected String getFileName() {
        return "solution.py";
    }

    @Override
    protected List<String> getEnvironment() {
        return List.of(
            "PYTHONUNBUFFERED=1",
            "MPLBACKEND=Agg",
            "MPLCONFIGDIR=/tmp"
        );
    }

    @Override
    protected String getRunScript() {
        return "exec python -u solution.py";
    }
}