package io.lightapm.core.config;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

/**
 * Agent 配置类
 */
public class AgentConfig {

    private String serviceName = "unknown-service";
    private String configFile;
    private boolean debugEnabled = false;
    private double samplingRate = 0.1;  // 默认 10% 采样率
    private final Map<String, String> properties = new HashMap<>();

    public String getServiceName() {
        return serviceName;
    }

    public void setServiceName(String serviceName) {
        this.serviceName = serviceName;
    }

    public String getConfigFile() {
        return configFile;
    }

    public void setConfigFile(String configFile) {
        this.configFile = configFile;
    }

    public boolean isDebugEnabled() {
        return debugEnabled;
    }

    public void setDebugEnabled(boolean debugEnabled) {
        this.debugEnabled = debugEnabled;
    }

    public double getSamplingRate() {
        return samplingRate;
    }

    public void setSamplingRate(double samplingRate) {
        this.samplingRate = samplingRate;
    }

    public void setProperty(String key, String value) {
        properties.put(key, value);
    }

    public String getProperty(String key) {
        return properties.get(key);
    }

    public String getProperty(String key, String defaultValue) {
        return properties.getOrDefault(key, defaultValue);
    }

    /**
     * 从配置文件加载配置
     * todo @yq 待优化成从 启动时加载配置优化：https://alidocs.dingtalk.com/i/nodes/qnYMoO1rWx0GxEkNuQ30r6RDW47Z3je9?utm_scene=person_space&sideCollapsed=true&iframeQuery=utm_source%253Dportal%2526utm_medium%253Dportal_new_tab_open&corpId=ding16ad63584e4a97f035c2f4657eb6378f
     */
    public void loadFromFile(String filePath) throws IOException {
        Properties props = new Properties();
        try (InputStream is = new FileInputStream(filePath)) {
            props.load(is);
        }

        // 覆盖已有配置
        if (props.containsKey("service.name")) {
            setServiceName(props.getProperty("service.name"));
        }
        if (props.containsKey("sampling.rate")) {
            setSamplingRate(Double.parseDouble(props.getProperty("sampling.rate")));
        }
        if (props.containsKey("debug")) {
            setDebugEnabled(Boolean.parseBoolean(props.getProperty("debug")));
        }

        // 存储所有配置
        for (String key : props.stringPropertyNames()) {
            setProperty(key, props.getProperty(key));
        }
    }
}