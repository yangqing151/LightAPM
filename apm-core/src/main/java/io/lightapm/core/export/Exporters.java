package io.lightapm.core.export;

import io.lightapm.core.JvmMetrics;
import io.lightapm.core.Span;
import io.lightapm.core.spi.ExporterRegistry;
import io.lightapm.core.spi.ExporterSpi;
import io.lightapm.core.logging.AgentLogger;

import java.util.List;

/**
 * 导出门面
 * instrumentation 模块通过这个类导出数据，不直接依赖 exporter
 */
public final class Exporters {

    private static final AgentLogger LOG = AgentLogger.getLogger(Exporters.class);
    private static volatile boolean enabled = true;

    private Exporters() {}

    /**
     * 导出单个 Span
     */
    public static void export(Span span) {
        if (!enabled || span == null) {
            return;
        }

        for (ExporterSpi exporter : ExporterRegistry.getExporters()) {
            try {
                if (exporter.isReady()) {
                    exporter.export(span);
                }
            } catch (Exception e) {
                LOG.error("Exporter failed: " + exporter.getName(), e);
            }
        }
    }

    /**
     * 批量导出 Span
     */
    public static void export(List<Span> spans) {
        if (!enabled || spans == null || spans.isEmpty()) {
            return;
        }

        for (ExporterSpi exporter : ExporterRegistry.getExporters()) {
            try {
                if (exporter.isReady()) {
                    exporter.export(spans);
                }
            } catch (Exception e) {
                LOG.error("Exporter failed: " + exporter.getName(), e);
            }
        }
    }

    /**
     * 导出 JVM 指标
     */
    public static void export(JvmMetrics metrics) {
        if (!enabled || metrics == null) {
            return;
        }

        for (ExporterSpi exporter : ExporterRegistry.getExporters()) {
            try {
                if (exporter.isReady()) {
                    exporter.export(metrics);
                }
            } catch (Exception e) {
                LOG.error("Exporter failed: " + exporter.getName(), e);
            }
        }
    }

    /**
     * 刷新所有导出器
     */
    public static void flush() {
        for (ExporterSpi exporter : ExporterRegistry.getExporters()) {
            try {
                exporter.flush();
            } catch (Exception e) {
                LOG.error("Flush failed for exporter: " + exporter.getName(), e);
            }
        }
    }

    /**
     * 启用/禁用导出
     */
    public static void setEnabled(boolean flag) {
        enabled = flag;
        LOG.info("Exporters " + (flag ? "enabled" : "disabled"));
    }

    /**
     * 检查是否有可用的导出器
     */
    public static boolean isReady() {
        return enabled && ExporterRegistry.hasExporters();
    }
}