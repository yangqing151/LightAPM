package io.lightapm.core;

import io.lightapm.core.config.AgentConfig;
import io.lightapm.core.context.ContextManager;
import io.lightapm.core.logging.AgentLogger;
import io.lightapm.core.spi.ExporterRegistry;
import io.lightapm.core.spi.ExporterSpi;

import java.util.ServiceLoader;

/**
 * Agent 初始化器
 */
public class AgentInitializer {

    private static final AgentLogger LOG = AgentLogger.getLogger(AgentInitializer.class);
    private static volatile boolean initialized = false;

    public static void initialize(AgentConfig config) {
        if (initialized) {
            LOG.warn("Agent already initialized");
            return;
        }

        LOG.info("Initializing LightAPM core components...");

        // 1. 设置日志级别
        AgentLogger.setDebugEnabled(config.isDebugEnabled());

        // 2. 初始化采样器 todo @yq 待实现
//        Sampler.init(config.getSamplingRate());

        // 3. 初始化上下文管理器
        ContextManager.init();

        // 4.  初始化导出器注册中心（只是准备，不创建任何导出器）
        ExporterRegistry.init();


        initialized = true;
        LOG.info("LightAPM core initialized");
    }

    public static boolean isInitialized() {
        return initialized;
    }
}