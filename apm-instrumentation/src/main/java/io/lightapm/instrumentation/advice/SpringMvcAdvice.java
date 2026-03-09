package io.lightapm.instrumentation.advice;

import io.lightapm.core.context.ContextManager;
import io.lightapm.core.Span;
import io.lightapm.core.context.TraceContext;
import io.lightapm.core.export.Exporters;
import io.lightapm.core.logging.AgentLogger;
import net.bytebuddy.asm.Advice;

import java.lang.reflect.Method;

/**
 * Spring MVC 增强 Advice
 * 拦截 @RequestMapping、@GetMapping 等方法
 */
public class SpringMvcAdvice {

    // 使用 ThreadLocal 存储每个请求的开始时间，避免参数传递
    private static final ThreadLocal<Long> START_TIME = new ThreadLocal<>();

    // 存储当前请求的 Span，用于在异常时也能获取到
    private static final ThreadLocal<Span> CURRENT_SPAN = new ThreadLocal<>();

    private static final AgentLogger LOG = AgentLogger.getLogger(SpringMvcAdvice.class);


    /**
     * 方法进入时拦截
     */
    @Advice.OnMethodEnter
    public static void onEnter(@Advice.This Object handlerMethod,
                               @Advice.Argument(0) Object request,
                               @Advice.Argument(1) Object response,
                               @Advice.Argument(2) Object modelAndViewContainer,
                               @Advice.Argument(3) Object[] args) {
        try {
            // 记录开始时间
            long startTime = System.currentTimeMillis();
            START_TIME.set(startTime);

            // 获取请求信息
            String httpMethod = getHttpMethod(request);
            String requestURI = getRequestURI(request);
            String traceId = extractTraceId(request);

            // 获取 Controller 和方法信息
            String controllerName = getControllerName(handlerMethod);
            String methodName = getMethodName(handlerMethod);
            String operationName = buildOperationName(controllerName, methodName, httpMethod, requestURI);

            // 创建或继续 Trace
            TraceContext context = null;
            if (traceId != null && !traceId.isEmpty()) {
                // 有传入的 Trace ID，继续链路
//                context = ContextManager.continueTrace(traceId); // todo @yq 待实现
                context = ContextManager.getCurrentContext(); // todo @yq 有问题，可能不是一个traceid
                // todo @yq 这 目标是先实现一个Spring请求的trace
                LOG.debug("Continuing trace: " + traceId);
            } else {
                // 新的请求，开始新 Trace
                context = ContextManager.startTrace(operationName);
                LOG.debug("Starting new trace: " + (context != null ? context.getTraceId() : "null"));
            }

            // 如果采样，添加标签
            if (context != null && context.isSampled()) {
                Span currentSpan = ContextManager.getCurrentSpan();
                if (currentSpan != null) {
                    CURRENT_SPAN.set(currentSpan);

                    // 添加 HTTP 标签
                    currentSpan.addTag("http.method", httpMethod);
                    currentSpan.addTag("http.url", requestURI);
                    currentSpan.addTag("http.host", getServerName(request));
                    currentSpan.addTag("http.port", String.valueOf(getServerPort(request)));

                    // 添加 Spring MVC 标签
                    currentSpan.addTag("spring.controller", controllerName);
                    currentSpan.addTag("spring.handler", methodName);
                    currentSpan.addTag("component", "spring-mvc");

                    // 添加请求参数（可选，可配置）
                    if (isCaptureArgs()) {
                        String queryString = getQueryString(request);
                        if (queryString != null && !queryString.isEmpty()) {
                            currentSpan.addTag("http.query", queryString);
                        }
                    }

                    // 添加客户端信息
                    String remoteAddr = getRemoteAddr(request);
                    if (remoteAddr != null) {
                        currentSpan.addTag("http.client_ip", remoteAddr);
                    }

                    // 添加 User-Agent
                    String userAgent = getUserAgent(request);
                    if (userAgent != null) {
                        currentSpan.addTag("http.user_agent", userAgent);
                    }
                }
            }

        } catch (Exception e) {
            LOG.debug("Failed in SpringMvcAdvice.onEnter: " + e.getMessage());
            // 确保开始时间被记录
            START_TIME.set(System.currentTimeMillis());
        }
    }

    /**
     * 方法退出时拦截（正常返回）
     */
    @Advice.OnMethodExit
    public static void onExit(@Advice.Return Object result) {
        try {
            Span span = CURRENT_SPAN.get();
            if (span == null) {
                span = ContextManager.getCurrentSpan();
            }

            if (span != null) {
                // 计算耗时
                Long startTime = START_TIME.get();
                if (startTime != null) {
                    long cost = System.currentTimeMillis() - startTime;
                    span.setDurationMs((int) cost);
                }

                // 添加响应状态码
                int statusCode = getStatusCodeFromResponse(result);
                span.addTag("http.status_code", String.valueOf(statusCode));

                // 添加响应大小（如果可能）
                Long responseSize = getResponseSize(result);
                if (responseSize != null) {
                    span.addTag("http.response_size", String.valueOf(responseSize));
                }

                // 导出 Span
                Exporters.export(span);
                LOG.debug("Exported span: " + span.getOperationName() +
                        " duration: " + span.getDurationMs() + "ms");
            }

            // 结束 Span
            ContextManager.endSpan();

        } catch (Exception e) {
            LOG.debug("Failed in SpringMvcAdvice.onExit: " + e.getMessage());
        } finally {
            // 清理 ThreadLocal
            START_TIME.remove();
            CURRENT_SPAN.remove();
        }
    }

    /**
     * 方法异常退出时拦截
     */
    @Advice.OnMethodExit(onThrowable = Throwable.class)
    public static void onExitWithException(@Advice.Thrown Throwable thrown) {
        if (thrown == null) {
            return;
        }

        try {
            Span span = CURRENT_SPAN.get();
            if (span == null) {
                span = ContextManager.getCurrentSpan();
            }

            if (span != null) {
                // 计算耗时
                Long startTime = START_TIME.get();
                if (startTime != null) {
                    long cost = System.currentTimeMillis() - startTime;
                    span.setDurationMs((int) cost);
                }

                // 标记错误
                span.setError(true);
                span.setErrorMsg(thrown.getMessage());
                span.addTag("http.status_code", String.valueOf(getErrorStatusCode(thrown)));

                // 添加异常堆栈（可选，可配置）
                if (isCaptureStackTrace()) {
                    StringBuilder stackTrace = new StringBuilder();
                    for (StackTraceElement element : thrown.getStackTrace()) {
                        if (stackTrace.length() > 0) {
                            stackTrace.append("\n");
                        }
                        stackTrace.append(element.toString());
                        if (stackTrace.length() > 1000) { // 限制长度
                            stackTrace.append("\n...");
                            break;
                        }
                    }
                    span.addTag("error.stack", stackTrace.toString());
                }

                // 导出 Span
                Exporters.export(span);
                LOG.debug("Exported error span: " + span.getOperationName() +
                        " error: " + thrown.getMessage());
            }

            // 结束 Span
            ContextManager.endSpan();

        } catch (Exception e) {
            LOG.debug("Failed in SpringMvcAdvice.onExitWithException: " + e.getMessage());
        } finally {
            // 清理 ThreadLocal
            START_TIME.remove();
            CURRENT_SPAN.remove();
        }
    }


    // ========== 工具方法 ==========
    private static String getHttpMethod(Object request) {
        try {
            Method getMethod = request.getClass().getMethod("getMethod");
            return (String) getMethod.invoke(request);
        } catch (Exception e) {
            return "UNKNOWN";
        }
    }

    private static String getRequestURI(Object request) {
        try {
            Method getURI = request.getClass().getMethod("getRequestURI");
            return (String) getURI.invoke(request);
        } catch (Exception e) {
            return "";
        }
    }

    private static String getQueryString(Object request) {
        try {
            Method getQuery = request.getClass().getMethod("getQueryString");
            return (String) getQuery.invoke(request);
        } catch (Exception e) {
            return null;
        }
    }

    private static String getServerName(Object request) {
        try {
            Method getServerName = request.getClass().getMethod("getServerName");
            return (String) getServerName.invoke(request);
        } catch (Exception e) {
            return "unknown";
        }
    }

    private static int getServerPort(Object request) {
        try {
            Method getServerPort = request.getClass().getMethod("getServerPort");
            return (int) getServerPort.invoke(request);
        } catch (Exception e) {
            return 80;
        }
    }

    private static String getRemoteAddr(Object request) {
        try {
            // 优先获取 X-Forwarded-For 头
            Method getHeader = request.getClass().getMethod("getHeader", String.class);
            String forwarded = (String) getHeader.invoke(request, "X-Forwarded-For");
            if (forwarded != null && !forwarded.isEmpty()) {
                return forwarded.split(",")[0].trim();
            }

            // 如果没有代理，获取远程地址
            Method getRemoteAddr = request.getClass().getMethod("getRemoteAddr");
            return (String) getRemoteAddr.invoke(request);
        } catch (Exception e) {
            return null;
        }
    }

    private static String getUserAgent(Object request) {
        try {
            Method getHeader = request.getClass().getMethod("getHeader", String.class);
            return (String) getHeader.invoke(request, "User-Agent");
        } catch (Exception e) {
            return null;
        }
    }

    private static String extractTraceId(Object request) {
        try {
            Method getHeader = request.getClass().getMethod("getHeader", String.class);

            // 尝试多个可能的 Trace ID 头
            String traceId = (String) getHeader.invoke(request, "X-Trace-Id");
            if (traceId == null) {
                traceId = (String) getHeader.invoke(request, "X-Request-Id");
            }
            if (traceId == null) {
                traceId = (String) getHeader.invoke(request, "traceparent"); // W3C Trace Context
            }
            return traceId;
        } catch (Exception e) {
            return null;
        }
    }

    private static String getControllerName(Object handlerMethod) {
        try {
            Method getBeanType = handlerMethod.getClass().getMethod("getBeanType");
            Class<?> beanType = (Class<?>) getBeanType.invoke(handlerMethod);
            return beanType.getName();
        } catch (Exception e) {
            return "UnknownController";
        }
    }

    private static String getMethodName(Object handlerMethod) {
        try {
            Method getMethod = handlerMethod.getClass().getMethod("getMethod");
            Method method = (Method) getMethod.invoke(handlerMethod);
            return method.getName();
        } catch (Exception e) {
            return "unknown";
        }
    }

    private static String buildOperationName(String controller, String method, String httpMethod, String uri) {
        // 格式：SpringMVC: ControllerName.methodName() HTTP_METHOD /uri
        return String.format("SpringMVC: %s.%s() %s %s",
                controller.substring(controller.lastIndexOf('.') + 1),
                method,
                httpMethod,
                uri);
    }

    private static int getStatusCodeFromResponse(Object result) {
        if (result == null) {
            return 200;
        }

        // 处理 ResponseEntity
        if (result.getClass().getName().contains("ResponseEntity")) {
            try {
                Method getStatusCode = result.getClass().getMethod("getStatusCode");
                Object statusCode = getStatusCode.invoke(result);
                Method valueMethod = statusCode.getClass().getMethod("value");
                return (int) valueMethod.invoke(statusCode);
            } catch (Exception e) {
                // ignore
            }
        }

        return 200;
    }

    private static Long getResponseSize(Object result) {
        if (result == null) {
            return null;
        }

        // 尝试获取响应体大小
        try {
            if (result instanceof byte[]) {
                return (long) ((byte[]) result).length;
            }
            if (result instanceof String) {
                return (long) ((String) result).length();
            }
        } catch (Exception e) {
            // ignore
        }

        return null;
    }

    private static String getErrorStatusCode(Throwable thrown) {
        // 尝试从 Spring 的异常中提取状态码

        return "500"; // 默认服务器错误
    }

    // ========== 配置检查 ==========

    private static boolean isCaptureArgs() {
        // TODO: 从配置中心读取
        return false; // 默认不捕获请求参数，避免敏感信息
    }

    private static boolean isCaptureStackTrace() {
        // TODO: 从配置中心读取
        return true; // 默认捕获堆栈
    }
}