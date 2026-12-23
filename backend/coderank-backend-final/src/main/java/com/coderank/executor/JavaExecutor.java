package com.coderank.executor;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;


@Component
public class JavaExecutor extends AbstractDockerExecutor {

    /** Image name is configurable; it is reused from the local Docker cache (never pulled per run). */
    @Value("${app.execution.image.java:eclipse-temurin:21-jdk}")
    private String image;

    @Override
    public String getDockerImage() {
        return image;
    }

    @Override
    protected String getFileName() {
        return "Main.java";
    }

    @Override
    protected String getRunScript() {
        return "javac -encoding UTF-8 -d /tmp/out Main.java || exit " + COMPILE_FAILED_EXIT_CODE
                + "; exec java -Xshare:auto -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -Xmx192m -cp /tmp/out Main";
    }
}
