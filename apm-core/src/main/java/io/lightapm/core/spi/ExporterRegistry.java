package io.lightapm.core.spi;

import io.lightapm.core.logging.AgentLogger;
import java.util.List;
import java.util.ServiceLoader;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 导出器注册中心
 * core 模块只负责注册和调用，不依赖具体实现
 */
public class ExporterRegistry {

    private static final AgentLogger LOG = AgentLogger.getLogger(ExporterRegistry.class);
    private static final List<ExporterSpi> EXPORTERS = new CopyOnWriteArrayList<>();
    private static volatile boolean initialized = false;

    /**
     * 注册导出器（由 exporter 模块在初始化时调用）
     */
    public static void register(ExporterSpi exporter) {
        if (exporter != null && !EXPORTERS.contains(exporter)) { // todo @yq 应该用name来区分
            EXPORTERS.add(exporter);
            LOG.info("Registered exporter: " + exporter.getName());
        }
    }

    /**
     * 注销导出器
     */
    public static void unregister(ExporterSpi exporter) {
        EXPORTERS.remove(exporter);
        LOG.info("Unregistered exporter: " + exporter.getName());
    }

    /**
     * 获取所有注册的导出器
     */
    public static List<ExporterSpi> getExporters() {
        return EXPORTERS;
    }

    /**
     * 获取指定名称的导出器
     */
    public static ExporterSpi getExporter(String name) {
        for (ExporterSpi exporter : EXPORTERS) {
            if (exporter.getName().equals(name)) {
                return exporter;
            }
        }
        return null;
    }

    /**
     * 检查是否有注册的导出器
     */
    public static boolean hasExporters() {
        return !EXPORTERS.isEmpty();
    }

    /**
     * 初始化注册中心
     */
    public static void init() {
        if (initialized) {
            return;
        }

        LOG.info("Initializing ExporterRegistry, discovering exporters via ServiceLoader...");

        // 通过 ServiceLoader 自动发现并注册所有导出器
        int count = 0;
        ServiceLoader<ExporterSpi> serviceLoader = ServiceLoader.load(ExporterSpi.class);
        for (ExporterSpi exporter : serviceLoader) {
            try {
                // 检查导出器是否就绪
                if (exporter.isReady()) {
                    register(exporter);
                    count++;
                    LOG.debug("Auto-registered exporter: " + exporter.getName());
                } else {
                    LOG.warn("Exporter " + exporter.getName() + " is not ready, skipping");
                }
            } catch (Exception e) {
                LOG.error("Failed to register exporter: " +
                        (exporter != null ? exporter.getName() : "unknown"), e);
            }
        }

        initialized = true;
        LOG.info("ExporterRegistry initialized, found " + count + " exporters");

        // 如果没有找到任何导出器，给出警告
        if (count == 0) {
            LOG.warn("No exporters found via ServiceLoader. " +
                    "Make sure META-INF/services/io.lightapm.core.spi.ExporterSpi exists");
        }
    }

    /**
     * 清理注册中心
     */
    public static void shutdown() {
        for (ExporterSpi exporter : EXPORTERS) {
            try {
                exporter.close();
            } catch (Exception e) {
                LOG.error("Failed to close exporter: " + exporter.getName(), e);
            }
        }
        EXPORTERS.clear();
        initialized = false;
        LOG.info("ExporterRegistry shutdown");
    }
}