package dev.showcase.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * TLS 证书探测配置，仅由服务端配置决定目标主机、端口与 SNI，绝不接受请求参数覆盖。
 */
@Component
@ConfigurationProperties(prefix = "app.tls-probe")
public class TlsProbeProperties {
    private boolean enabled = true;
    private String connectHost = "host.docker.internal";
    private int port = 443;
    private String sniHost = "";
    private int warningDays = 30;
    private int timeoutMs = 5000;
    private int successCacheSec = 600;
    private int errorCacheSec = 30;
    private int refreshCooldownSec = 10;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getConnectHost() {
        return connectHost;
    }

    public void setConnectHost(String connectHost) {
        this.connectHost = connectHost;
    }

    public int getPort() {
        return port;
    }

    public void setPort(int port) {
        this.port = port;
    }

    public String getSniHost() {
        return sniHost;
    }

    public void setSniHost(String sniHost) {
        this.sniHost = sniHost;
    }

    public int getWarningDays() {
        return warningDays;
    }

    public void setWarningDays(int warningDays) {
        this.warningDays = warningDays;
    }

    public int getTimeoutMs() {
        return timeoutMs;
    }

    public void setTimeoutMs(int timeoutMs) {
        this.timeoutMs = timeoutMs;
    }

    public int getSuccessCacheSec() {
        return successCacheSec;
    }

    public void setSuccessCacheSec(int successCacheSec) {
        this.successCacheSec = successCacheSec;
    }

    public int getErrorCacheSec() {
        return errorCacheSec;
    }

    public void setErrorCacheSec(int errorCacheSec) {
        this.errorCacheSec = errorCacheSec;
    }

    public int getRefreshCooldownSec() {
        return refreshCooldownSec;
    }

    public void setRefreshCooldownSec(int refreshCooldownSec) {
        this.refreshCooldownSec = refreshCooldownSec;
    }
}
