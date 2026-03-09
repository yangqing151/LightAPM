package io.lightapm.core.context;


import io.lightapm.core.Span;

import java.util.ArrayList;
import java.util.List;

/**
 * Trace 上下文
 * 包含整个调用链的信息
 */
public class TraceContext {

    private String traceId;
    private boolean sampled = true;
    private Span rootSpan;
    private Span currentSpan;
    private final List<Span> completedSpans = new ArrayList<>();

    public String getTraceId() {
        return traceId;
    }

    public void setTraceId(String traceId) {
        this.traceId = traceId;
    }

    public boolean isSampled() {
        return sampled;
    }

    public void setSampled(boolean sampled) {
        this.sampled = sampled;
    }

    public Span getRootSpan() {
        return rootSpan;
    }

    public void setRootSpan(Span rootSpan) {
        this.rootSpan = rootSpan;
    }

    public Span getCurrentSpan() {
        return currentSpan;
    }

    public void setCurrentSpan(Span currentSpan) {
        this.currentSpan = currentSpan;
    }

    public void addCompletedSpan(Span span) {
        completedSpans.add(span);
    }

    public List<Span> getCompletedSpans() {
        return new ArrayList<>(completedSpans);
    }

    public int getSpanCount() {
        return completedSpans.size() + (currentSpan != null ? 1 : 0);
    }

    @Override
    public String toString() {
        return "TraceContext{" +
                "traceId='" + traceId + '\'' +
                ", sampled=" + sampled +
                ", currentSpan=" + (currentSpan != null ? currentSpan.getOperationName() : "null") +
                ", spanCount=" + getSpanCount() +
                '}';
    }
}