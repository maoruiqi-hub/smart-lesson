package com.neu.CoursePlatform.integration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** Runtime configuration supplied by the joint start script through COURSEWEAVE_* variables. */
@Component
@ConfigurationProperties(prefix = "courseweave")
public class CourseWeaveIntegrationProperties {
    private boolean enabled;
    private String baseUrl;
    private String bindingsFile;
    private long connectTimeoutMs = 2000;
    private long readTimeoutMs = 5000;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public String getBindingsFile() {
        return bindingsFile;
    }

    public void setBindingsFile(String bindingsFile) {
        this.bindingsFile = bindingsFile;
    }

    public long getConnectTimeoutMs() {
        return connectTimeoutMs;
    }

    public void setConnectTimeoutMs(long connectTimeoutMs) {
        this.connectTimeoutMs = connectTimeoutMs;
    }

    public long getReadTimeoutMs() {
        return readTimeoutMs;
    }

    public void setReadTimeoutMs(long readTimeoutMs) {
        this.readTimeoutMs = readTimeoutMs;
    }
}
