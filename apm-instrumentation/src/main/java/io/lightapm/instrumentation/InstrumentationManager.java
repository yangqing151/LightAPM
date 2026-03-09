package io.lightapm.instrumentation;

import io.lightapm.core.Span;
import io.lightapm.core.config.AgentConfig;
import io.lightapm.core.context.ContextManager;
import io.lightapm.core.export.Exporters;
import io.lightapm.core.logging.AgentLogger;
import io.lightapm.instrumentation.advice.SpringMvcAdvice;
import net.bytebuddy.agent.builder.AgentBuilder;
import net.bytebuddy.asm.Advice;
import net.bytebuddy.description.NamedElement;
import net.bytebuddy.description.type.TypeDescription;
import net.bytebuddy.dynamic.DynamicType;
import net.bytebuddy.matcher.ElementMatcher;
import net.bytebuddy.matcher.ElementMatchers;
import net.bytebuddy.utility.JavaModule;

import java.lang.instrument.Instrumentation;
import java.security.ProtectionDomain;

import static net.bytebuddy.matcher.ElementMatchers.isAnnotatedWith;

/**
 * Instrumentation 管理器
 */
public class InstrumentationManager {

    private static final AgentLogger LOG = AgentLogger.getLogger(InstrumentationManager.class);
    private static final InstrumentationManager INSTANCE = new InstrumentationManager();

    private InstrumentationManager() {}

    public static InstrumentationManager getInstance() {
        return INSTANCE;
    }

    public void install(Instrumentation inst, AgentConfig config) {
        LOG.info("Installing instrumentation plugins...");

        // 创建 AgentBuilder
        AgentBuilder agentBuilder = new AgentBuilder.Default()
                .disableClassFormatChanges()
                .with(AgentBuilder.RedefinitionStrategy.RETRANSFORMATION)
                .with(new AgentBuilder.InitializationStrategy.SelfInjection.Eager());

        // 安装各个插件
        agentBuilder = installServletPlugin(agentBuilder, config);
        agentBuilder = installSpringPlugin(agentBuilder, config);
        agentBuilder = installJdbcPlugin(agentBuilder, config);
        agentBuilder = installOkHttpPlugin(agentBuilder, config);
        agentBuilder = installRedisPlugin(agentBuilder, config);

        // 安装到 Instrumentation
        agentBuilder.installOn(inst);
        LOG.info("All instrumentation plugins installed");
    }

    private AgentBuilder installSpringPlugin(AgentBuilder agentBuilder, AgentConfig config) {
        return agentBuilder.type(isSpringController()).transform(getTransformer(config));
    }

    private static AgentBuilder.RawMatcher isSpringController() {
        return (typeDescription, classLoader, module, classBeingRedefined, protectionDomain) ->
                typeDescription.isAnnotationValue("org.springframework.stereotype.Controller") ||
                        typeDescription.isAnnotationValue("org.springframework.web.bind.annotation.RestController");
    }

    private AgentBuilder.Transformer getTransformer(AgentConfig config) {
        return (builder, typeDescription, classLoader, module, protectionDomain) -> {
            LOG.debug("Enhancing Spring controller: " + typeDescription.getName());

            return builder.method(
                    // 匹配带有 @RequestMapping、@GetMapping 等方法
                    isAnnotatedWith(named("org.springframework.web.bind.annotation.RequestMapping"))
                            .or(isAnnotatedWith(named("org.springframework.web.bind.annotation.GetMapping")))
                            .or(isAnnotatedWith(named("org.springframework.web.bind.annotation.PostMapping")))
                            .or(isAnnotatedWith(named("org.springframework.web.bind.annotation.PutMapping")))
                            .or(isAnnotatedWith(named("org.springframework.web.bind.annotation.DeleteMapping")))
                            .or(isAnnotatedWith(named("org.springframework.web.bind.annotation.PatchMapping")))
            ).intercept(Advice.to(SpringMvcAdvice.class));
        };
    }

    private ElementMatcher.Junction<NamedElement> named(String name) {
        return ElementMatchers.named(name);
    }


    private AgentBuilder installServletPlugin(AgentBuilder builder, AgentConfig config) {
        return builder.type(ElementMatchers.namedOneOf(
                "javax.servlet.http.HttpServlet",
                "jakarta.servlet.http.HttpServlet"
        )).transform(new AgentBuilder.Transformer() {
            @Override
            public DynamicType.Builder<?> transform(DynamicType.Builder<?> builder,
                                                    TypeDescription typeDescription,
                                                    ClassLoader classLoader,
                                                    JavaModule module,
                                                    ProtectionDomain protectionDomain) {
                return builder.method(ElementMatchers.named("service"))
                        .intercept(Advice.to(ServletAdvice.class));
            }
        });
    }

    private AgentBuilder installJdbcPlugin(AgentBuilder builder, AgentConfig config) {
        return builder.type(ElementMatchers.named("java.sql.Statement"))
                .transform(new AgentBuilder.Transformer() {
                    @Override
                    public DynamicType.Builder<?> transform(DynamicType.Builder<?> builder,
                                                            TypeDescription typeDescription,
                                                            ClassLoader classLoader,
                                                            JavaModule module,
                                                            ProtectionDomain protectionDomain) {
                        return builder.method(ElementMatchers.named("executeQuery")
                                        .or(ElementMatchers.named("executeUpdate"))
                                        .or(ElementMatchers.named("execute")))
                                .intercept(Advice.to(JdbcAdvice.class));
                    }
                });
    }

    private AgentBuilder installOkHttpPlugin(AgentBuilder builder, AgentConfig config) {
        // todo @yq: 实现 OkHttp 插件
        return builder;
    }

    private AgentBuilder installRedisPlugin(AgentBuilder builder, AgentConfig config) {
        // todo @yq: 实现 Redis 插件
        return builder;
    }

    /**
     * Servlet 增强 Advice
     */
    public static class ServletAdvice {
        @Advice.OnMethodEnter
        public static long enter() {
            return System.currentTimeMillis();
        }

        @Advice.OnMethodExit
        public static void exit(@Advice.Enter long startTime) {
            long cost = System.currentTimeMillis() - startTime;

            // todo @yq: 记录 Span
            //  使用Exporter导出信息
            Span span = ContextManager.getCurrentSpan();
            if (span != null) {
                span.setDurationMs((int)(System.currentTimeMillis() - startTime));
                // 通过 Exporters 门面导出，不直接依赖 exporter 模块
                Exporters.export(span);
            }

        }
    }

    /**
     * JDBC 增强 Advice
     */
    public static class JdbcAdvice {
        @Advice.OnMethodEnter
        public static long enter(@Advice.Argument(0) Object sql) {
            return System.currentTimeMillis();
        }

        @Advice.OnMethodExit
        public static void exit(@Advice.Enter long startTime,
                                @Advice.Thrown Throwable t) {
            long cost = System.currentTimeMillis() - startTime;
            // todo @yq: 记录 SQL 执行
        }
    }
}