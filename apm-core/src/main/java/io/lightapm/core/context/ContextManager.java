package io.lightapm.core.context;

import io.lightapm.core.Span;
import io.lightapm.core.logging.AgentLogger;

import java.util.Stack;
import java.util.UUID;

/**
 * 上下文管理器
 * 负责 Trace 上下文的创建、存储和传递
 * 使用 ThreadLocal 保证线程隔离
 */
public class ContextManager {

    private static final AgentLogger LOG = AgentLogger.getLogger(ContextManager.class);
    
    // 是否启用
    private static volatile boolean enabled = true;
    
    // 是否已初始化
    private static volatile boolean initialized = false;
    
    // 核心：存储当前线程的 Trace 上下文
    private static final ThreadLocal<TraceContext> CONTEXT_HOLDER = new ThreadLocal<>();
    
    // 支持嵌套调用（如一个请求内多次DB查询）
    private static final ThreadLocal<Stack<Span>> SPAN_STACK = new ThreadLocal<>();
    
    // 采样率
    private static volatile double samplingRate = 1.0;

    private ContextManager() {
        // 私有构造器
    }

    /**
     * 初始化上下文管理器
     */
    public static void init() {
        if (initialized) {
            LOG.warn("ContextManager already initialized");
            return;
        }
        
        // 注册 JVM 关闭钩子，清理资源
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            LOG.info("Cleaning up ContextManager...");
            clearAll();
        }));
        
        initialized = true;
        LOG.debug("ContextManager initialized");
    }

    /**
     * 设置采样率
     */
    public static void setSamplingRate(double rate) {
        samplingRate = Math.min(1.0, Math.max(0.0, rate));
        LOG.debug("Sampling rate set to: " + samplingRate);
    }

    /**
     * 开始一个新的 Trace（根 Span）
     */
    public static TraceContext startTrace(String operationName) {
        if (!enabled || !initialized) {
            return null;
        }
        
        // 采样决策
        boolean sampled = shouldSample();
        
        // 创建 Trace 上下文
        TraceContext context = new TraceContext();
        context.setTraceId(generateTraceId());
        context.setSampled(sampled);
        
        // 创建根 Span
        Span rootSpan = new Span();
        rootSpan.setTraceId(context.getTraceId());
        rootSpan.setSpanId(generateSpanId());
        rootSpan.setParentSpanId("0"); // 根 Span 父 ID 为 0
        rootSpan.setOperationName(operationName);
        rootSpan.setStartTime(System.currentTimeMillis());
        rootSpan.setSampled(sampled);
        
        context.setRootSpan(rootSpan);
        context.setCurrentSpan(rootSpan);
        
        // 存入 ThreadLocal
        CONTEXT_HOLDER.set(context);
        
        // 初始化 Span 栈
        Stack<Span> stack = new Stack<>();
        stack.push(rootSpan);
        SPAN_STACK.set(stack);
        
        LOG.debug("Started trace: " + context.getTraceId() + " [" + operationName + "]");
        return context;
    }

    /**
     * 开始一个新的 Span（子调用）
     */
    public static Span startSpan(String operationName) {
        if (!enabled || !initialized) {
            return null;
        }
        
        TraceContext context = CONTEXT_HOLDER.get();
        if (context == null || !context.isSampled()) {
            return null; // 没有上下文或不采样
        }
        
        // 创建子 Span
        Span parentSpan = context.getCurrentSpan();
        Span childSpan = new Span();
        childSpan.setTraceId(context.getTraceId());
        childSpan.setSpanId(generateSpanId());
        childSpan.setParentSpanId(parentSpan.getSpanId());
        childSpan.setOperationName(operationName);
        childSpan.setStartTime(System.currentTimeMillis());
        childSpan.setSampled(context.isSampled());
        
        // 更新当前 Span
        context.setCurrentSpan(childSpan);
        
        // 入栈
        Stack<Span> stack = SPAN_STACK.get();
        if (stack != null) {
            stack.push(childSpan);
        }
        
        LOG.debug("Started span: " + childSpan.getSpanId() + " [" + operationName + "]");
        return childSpan;
    }

    /**
     * 结束当前 Span
     */
    public static void endSpan() {
        if (!enabled || !initialized) {
            return;
        }
        
        TraceContext context = CONTEXT_HOLDER.get();
        if (context == null) {
            return;
        }
        
        Stack<Span> stack = SPAN_STACK.get();
        if (stack == null || stack.isEmpty()) {
            // 栈为空，说明已经结束
            return;
        }
        
        // 弹出当前 Span
        Span currentSpan = stack.pop();
        if (currentSpan == null) {
            return;
        }
        
        // 设置结束时间
        currentSpan.setEndTime(System.currentTimeMillis());
        currentSpan.setDurationMs((int) (currentSpan.getEndTime() - currentSpan.getStartTime()));
        
        LOG.debug("Ended span: " + currentSpan.getSpanId() + 
                  " duration: " + currentSpan.getDurationMs() + "ms");
        
        if (stack.isEmpty()) {
            // 根 Span 结束，清理上下文
            LOG.debug("Trace finished: " + context.getTraceId());
            clear();
        } else {
            // 恢复父 Span
            context.setCurrentSpan(stack.peek());
        }
    }

    /**
     * 结束整个 Trace（并返回完整的 Trace 数据）
     */
    public static TraceContext endTrace() {
        if (!enabled || !initialized) {
            return null;
        }
        
        TraceContext context = CONTEXT_HOLDER.get();
        if (context == null) {
            return null;
        }
        
        // 结束所有未结束的 Span
        Stack<Span> stack = SPAN_STACK.get();
        if (stack != null) {
            while (!stack.isEmpty()) {
                endSpan();
            }
        }
        
        // 获取完整的上下文
        TraceContext completedContext = context;
        
        // 清理
        clear();
        
        LOG.debug("Trace ended: " + completedContext.getTraceId());
        return completedContext;
    }

    /**
     * 获取当前 Trace 上下文
     */
    public static TraceContext getCurrentContext() {
        if (!enabled || !initialized) {
            return null;
        }
        return CONTEXT_HOLDER.get();
    }

    /**
     * 获取当前 Span
     */
    public static Span getCurrentSpan() {
        if (!enabled || !initialized) {
            return null;
        }
        
        TraceContext context = CONTEXT_HOLDER.get();
        return context != null ? context.getCurrentSpan() : null;
    }

    /**
     * 获取当前 Trace ID
     */
    public static String getCurrentTraceId() {
        if (!enabled || !initialized) {
            return null;
        }
        
        TraceContext context = CONTEXT_HOLDER.get();
        return context != null ? context.getTraceId() : null;
    }

    /**
     * 获取当前 Span ID
     */
    public static String getCurrentSpanId() {
        if (!enabled || !initialized) {
            return null;
        }
        
        Span currentSpan = getCurrentSpan();
        return currentSpan != null ? currentSpan.getSpanId() : null;
    }

    /**
     * 设置当前 Span 的错误信息
     */
    public static void setCurrentSpanError(String errorMsg) {
        if (!enabled || !initialized) {
            return;
        }
        
        Span currentSpan = getCurrentSpan();
        if (currentSpan != null) {
            currentSpan.setError(true);
            currentSpan.setErrorMsg(errorMsg);
        }
    }

    /**
     * 给当前 Span 添加 Tag
     */
    public static void addTag(String key, String value) {
        if (!enabled || !initialized) {
            return;
        }
        
        Span currentSpan = getCurrentSpan();
        if (currentSpan != null) {
            currentSpan.addTag(key, value);
        }
    }

    /**
     * 清理当前线程的上下文
     */
    public static void clear() {
        CONTEXT_HOLDER.remove();
        SPAN_STACK.remove();
        LOG.debug("Cleared context for current thread");
    }

    /**
     * 清理所有线程的上下文（慎用！）
     */
    public static void clearAll() {
        // ThreadLocal 无法直接清理所有线程，这里只是标记
        LOG.warn("clearAll() called - this only affects current thread");
        clear();
    }

    /**
     * 启用/禁用上下文管理
     */
    public static void setEnabled(boolean flag) {
        enabled = flag;
        if (!enabled) {
            clear();
        }
        LOG.debug("ContextManager " + (flag ? "enabled" : "disabled"));
    }

    /**
     * 采样决策
     */
    private static boolean shouldSample() {
        if (samplingRate >= 1.0) {
            return true;
        }
        if (samplingRate <= 0.0) {
            return false;
        }
        return Math.random() < samplingRate;
    }

    /**
     * 生成 Trace ID (64位 hex)
     * todo @yq 确认是否符合规范
     */
    private static String generateTraceId() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    /**
     * 生成 Span ID (16位 hex)
     */
    private static String generateSpanId() {
        return Long.toHexString(System.nanoTime()) + 
               Integer.toHexString(Thread.currentThread().hashCode());
    }
}