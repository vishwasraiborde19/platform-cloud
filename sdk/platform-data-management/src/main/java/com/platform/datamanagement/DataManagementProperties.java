package com.platform.datamanagement;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/** {@code platform.data-management.kms.*}. Setting {@code url} switches the SDK on. */
@ConfigurationProperties("platform.data-management.kms")
public class DataManagementProperties {

    /** Base URL of platform-kms-server, e.g. https://kms.internal:9300 */
    private String url;
    private String clientId;
    private String clientSecret;
    private Duration connectTimeout = Duration.ofSeconds(2);
    private Duration readTimeout = Duration.ofSeconds(10);

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public String getClientId() {
        return clientId;
    }

    public void setClientId(String clientId) {
        this.clientId = clientId;
    }

    public String getClientSecret() {
        return clientSecret;
    }

    public void setClientSecret(String clientSecret) {
        this.clientSecret = clientSecret;
    }

    public Duration getConnectTimeout() {
        return connectTimeout;
    }

    public void setConnectTimeout(Duration connectTimeout) {
        this.connectTimeout = connectTimeout;
    }

    public Duration getReadTimeout() {
        return readTimeout;
    }

    public void setReadTimeout(Duration readTimeout) {
        this.readTimeout = readTimeout;
    }
}
