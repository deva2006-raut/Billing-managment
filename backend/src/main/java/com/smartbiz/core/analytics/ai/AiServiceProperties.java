package com.smartbiz.core.analytics.ai;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "smartbiz.ai-service")
public class AiServiceProperties {

    private String url = "http://localhost:8000";
    private String internalKey = "";
    private int connectTimeoutMs = 3000;
    private int readTimeoutMs = 8000;

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public String getInternalKey() {
        return internalKey;
    }

    public void setInternalKey(String internalKey) {
        this.internalKey = normalizeInternalKey(internalKey);
    }

    private static String normalizeInternalKey(String raw) {
        return raw == null ? "" : raw.trim();
    }

    public int getConnectTimeoutMs() {
        return connectTimeoutMs;
    }

    public void setConnectTimeoutMs(int connectTimeoutMs) {
        this.connectTimeoutMs = connectTimeoutMs;
    }

    public int getReadTimeoutMs() {
        return readTimeoutMs;
    }

    public void setReadTimeoutMs(int readTimeoutMs) {
        this.readTimeoutMs = readTimeoutMs;
    }
}
