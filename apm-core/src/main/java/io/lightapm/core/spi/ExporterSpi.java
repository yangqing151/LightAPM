package io.lightapm.core.spi;

import io.lightapm.core.JvmMetrics;
import io.lightapm.core.Span;

import java.util.List;

/**
 * 导出器 SPI 接口
 * 定义在 core 模块，由 exporter 模块实现
 */
public interface ExporterSpi {

    /**
     * 导出单个 Span
     */
    void export(Span span);

    /**
     * 批量导出 Span
     */
    void export(List<Span> spans);

    /**
     * 导出 JVM 指标
     */
    void export(JvmMetrics metrics);

    /**
     * 刷新缓冲区
     */
    void flush();

    /**
     * 关闭导出器
     */
    void close();

    /**
     * 导出器是否就绪
     */
    boolean isReady();

    /**
     * 获取导出器名称
     */
    String getName();


}