package io.lightapm.exporter;

import io.lightapm.core.JvmMetrics;
import io.lightapm.core.Span;
import io.lightapm.core.spi.ExporterSpi;
import io.lightapm.core.spi.ExporterRegistry;
import io.lightapm.core.logging.AgentLogger;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 控制台导出器实现
 * 依赖 core 的 SPI 接口，但不被 core 依赖
 */
public class ConsoleExporter implements ExporterSpi {

    private static final AgentLogger LOG = AgentLogger.getLogger(ConsoleExporter.class);
    private static final SimpleDateFormat DATE_FORMAT = new SimpleDateFormat("HH:mm:ss.SSS");
    private final AtomicLong spanCounter = new AtomicLong(0);
    private final boolean colorOutput;

    public ConsoleExporter() {
        this(true);
    }

    public ConsoleExporter(boolean colorOutput) {
        this.colorOutput = colorOutput;
    }

    @Override
    public void export(Span span) {
        long count = spanCounter.incrementAndGet();
        StringBuilder sb = new StringBuilder();

        sb.append("[").append(DATE_FORMAT.format(new Date())).append("] ");
        sb.append(String.format("[%05d] ", count));

        if (colorOutput && span.isError()) {
            sb.append("\u001B[31m");
        } else if (colorOutput) {
            sb.append("\u001B[32m");
        }

        sb.append("Span[").append(span.getTraceId(), 0, 8).append("...] ");
        sb.append(span.getOperationName()).append(" ");
        sb.append(span.getDurationMs()).append("ms");

        if (span.isError() && span.getErrorMsg() != null) {
            sb.append(" ERROR: ").append(span.getErrorMsg());
        }

        if (colorOutput) {
            sb.append("\u001B[0m");
        }

        System.out.println(sb.toString());
    }

    @Override
    public void export(List<Span> spans) {
        for (Span span : spans) {
            export(span);
        }
    }

    @Override
    public void export(JvmMetrics metrics) {
        // 控制台导出器可以选择不输出指标，或者简单输出
    }

    @Override
    public void flush() {
        System.out.flush();
    }

    @Override
    public void close() {
        flush();
        LOG.info("ConsoleExporter closed, exported: " + spanCounter.get() + " spans");
    }

    @Override
    public boolean isReady() {
        return true;
    }

    @Override
    public String getName() {
        return "console";
    }

    @Override
    public boolean equals(Object o) {
        // todo @yq 所有Exporter都要使用这个方法
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        ConsoleExporter that = (ConsoleExporter) o;
        return getName().equals(that.getName());
    }

    @Override
    public int hashCode() {
        return Objects.hash(getName());
    }
}