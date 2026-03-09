package io.lightapm.core;

import java.util.HashMap;
import java.util.Map;

/**
 * Span 数据模型
 * 代表一个调用单元
 */
public class Span {

    private String traceId;
    private String spanId;
    private String parentSpanId;
    private String operationName;
    private long startTime;
    private long endTime;
    private int durationMs;
    private boolean error;
    private String errorMsg;
    private boolean sampled = true;
    private final Map<String, String> tags = new HashMap<>();

    // getters and setters
    public String getTraceId() {
        return traceId;
    }

    public void setTraceId(String traceId) {
        this.traceId = traceId;
    }

    public String getSpanId() {
        return spanId;
    }

    public void setSpanId(String spanId) {
        this.spanId = spanId;
    }

    public String getParentSpanId() {
        return parentSpanId;
    }

    public void setParentSpanId(String parentSpanId) {
        this.parentSpanId = parentSpanId;
    }

    public String getOperationName() {
        return operationName;
    }

    public void setOperationName(String operationName) {
        this.operationName = operationName;
    }

    public long getStartTime() {
        return startTime;
    }

    public void setStartTime(long startTime) {
        this.startTime = startTime;
    }

    public long getEndTime() {
        return endTime;
    }

    public void setEndTime(long endTime) {
        this.endTime = endTime;
    }

    public int getDurationMs() {
        return durationMs;
    }

    public void setDurationMs(int durationMs) {
        this.durationMs = durationMs;
    }

    public boolean isError() {
        return error;
    }

    public void setError(boolean error) {
        this.error = error;
    }

    public String getErrorMsg() {
        return errorMsg;
    }

    public void setErrorMsg(String errorMsg) {
        this.errorMsg = errorMsg;
        if (errorMsg != null) {
            this.error = true;
        }
    }

    public boolean isSampled() {
        return sampled;
    }

    public void setSampled(boolean sampled) {
        this.sampled = sampled;
    }

    public void addTag(String key, String value) {
        if (key != null && value != null) {
            tags.put(key, value);
        }
    }

    public String getTag(String key) {
        return tags.get(key);
    }

    public Map<String, String> getTags() {
        return new HashMap<>(tags);
    }

    @Override
    public String toString() {
        return "Span{" +
                "traceId='" + traceId + '\'' +
                ", spanId='" + spanId + '\'' +
                ", parent='" + parentSpanId + '\'' +
                ", op='" + operationName + '\'' +
                ", duration=" + durationMs + "ms" +
                (error ? ", ERROR" : "") +
                '}';
    }
}