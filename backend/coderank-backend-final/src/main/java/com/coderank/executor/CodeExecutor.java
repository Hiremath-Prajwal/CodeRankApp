package com.coderank.executor;

import com.coderank.dto.Dtos.CodeRequest;
import com.coderank.dto.ExecutionResult;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/**
 * Strategy interface — each language implements this.
 * Adding a new language = implement this + register in ExecutorFactory.
 */
public interface CodeExecutor {

    /** Classic one-shot execution (POST /api/execute). */
    ExecutionResult execute(CodeRequest request);

    /**
     * Interactive execution (WebSocket console).
     * Step 1: write the source into a fresh isolated directory.
     */
    default Path prepareWorkspace(String code) throws IOException {
        throw new UnsupportedOperationException("Interactive execution not supported");
    }

    /**
     * Interactive execution (WebSocket console).
     * Step 2: docker command that keeps stdin open (-i) so the user can type while it runs.
     */
    default List<String> buildInteractiveCommand(Path workspace, String containerName) {
        throw new UnsupportedOperationException("Interactive execution not supported");
    }
}
