package io.lightapm.exporter;

import io.lightapm.core.config.AgentConfig;
import io.lightapm.core.logging.AgentLogger;
import io.lightapm.core.spi.ExporterRegistry;

/**
 * 导出器初始化器
 * 由 Agent 在合适的时候调用（或者通过 ServiceLoader 自动加载）
 */
public class ExporterInitializer {

    private static final AgentLogger LOG = AgentLogger.getLogger(ExporterInitializer.class);
    private static volatile boolean initialized = false;

    /**
     * 根据配置初始化导出器
     */
    public static void initFromConfig(AgentConfig config) {
        if (initialized) {
            LOG.warn("ExporterInitializer already initialized");
            return;
        }

        String exporterType = config.getProperty("exporter.type", "console");
        LOG.info("Initializing exporter: " + exporterType);

        switch (exporterType) {
            case "console":
                boolean color = Boolean.parseBoolean(config.getProperty("exporter.console.color", "true"));
                ExporterRegistry.register(new ConsoleExporter(color));
                break;

            case "file":
                String filePath = config.getProperty("exporter.file.path", "./lightapm.log");
                boolean rotate = Boolean.parseBoolean(config.getProperty("exporter.file.rotate", "true"));
                // todo @yq 待实现
//                ExporterRegistry.register(new FileExporter(filePath, rotate));
                break;

            default:
                LOG.warn("Unknown exporter type: " + exporterType + ", using console");
                ExporterRegistry.register(new ConsoleExporter());
        }

        initialized = true;
        LOG.info("Exporter initialized: " + exporterType);
    }

    /**
     * 手动注册导出器
     */
    public static void registerExporter(io.lightapm.core.spi.ExporterSpi exporter) {
        ExporterRegistry.register(exporter);
        LOG.info("Registered exporter: " + exporter.getName());
    }

    /**
     * 检查是否已初始化
     */
    public static boolean isInitialized() {
        return initialized;
    }
}