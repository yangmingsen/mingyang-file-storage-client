package top.yms.storage.client.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 与旧版保持相同的配置前缀 storage.client 及 host/port/sysId/token。
 */
@ConfigurationProperties(prefix = "storage.client")
public class StorageClientProperties {

    private String host = "localhost";
    private int port = 9005;
    private String sysId;
    private String token;

    /** 连接超时（毫秒） */
    private int connectTimeoutMs = 10000;

    /** 读取超时（毫秒），需容纳大文件上传/下载 */
    private int readTimeoutMs = 300000;

    public String getBaseUrl() {
        return "http://" + host + ":" + port;
    }

    public String getHost() {
        return host;
    }

    public void setHost(String host) {
        this.host = host;
    }

    public int getPort() {
        return port;
    }

    public void setPort(int port) {
        this.port = port;
    }

    public String getSysId() {
        return sysId;
    }

    public void setSysId(String sysId) {
        this.sysId = sysId;
    }

    public String getToken() {
        return token;
    }

    public void setToken(String token) {
        this.token = token;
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

    @Override
    public String toString() {
        return "StorageClientProperties{" +
                "host='" + host + '\'' +
                ", port=" + port +
                ", sysId='" + sysId + '\'' +
                ", connectTimeoutMs=" + connectTimeoutMs +
                ", readTimeoutMs=" + readTimeoutMs +
                '}';
    }
}
