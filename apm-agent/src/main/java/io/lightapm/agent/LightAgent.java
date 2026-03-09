package io.lightapm.agent;

import io.lightapm.core.AgentInitializer;
import io.lightapm.core.config.AgentConfig;
import io.lightapm.core.logging.AgentLogger;
import io.lightapm.exporter.ExporterInitializer;
import io.lightapm.instrumentation.InstrumentationManager;

import java.lang.instrument.Instrumentation;
import java.util.jar.JarFile;

/**
 * LightAPM Java Agent 入口类
 *
 * 使用方式：
 * java -javaagent:/path/to/light-apm-agent.jar=serviceName=my-app,config=/path/config.properties -jar app.jar
 *
 * @author lightapm.io
 * @since 1.0.0
 */
public class LightAgent {

    private static final AgentLogger LOG = AgentLogger.getLogger(LightAgent.class);
    private static final String AGENT_VERSION = getVersion();
    private static volatile boolean initialized = false;

    /**
     * JVM 启动时加载的入口方法 (JDK 5+)
     */
    public static void premain(String agentArgs, Instrumentation inst) {
        long startTime = System.currentTimeMillis();

        try {
            LOG.info("Starting LightAPM Agent, version: " + AGENT_VERSION);

            // 1. 极简解析 Agent 参数
            AgentConfig config = parseAgentArgs(agentArgs);
            LOG.info("Agent config loaded: serviceName=" + config.getServiceName() +
                    ", debug=" + config.isDebugEnabled());

            // 2. 将 agent jar 本身添加到系统类加载器的搜索路径
            addSelfToBootstrapClasspath(inst);

            // 3. 初始化核心组件（异步初始化，不阻塞应用启动）
            initializeAsync(config, inst, startTime);

        } catch (Throwable t) {
            // 绝对不能抛出异常，否则会阻止应用启动
            LOG.error("Failed to initialize LightAPM Agent", t);
        }
    }

    /**
     * JVM 运行时动态加载的入口方法 (JDK 6+)
     */
    public static void agentmain(String agentArgs, Instrumentation inst) {
        LOG.info("LightAPM Agent attached at runtime");
        premain(agentArgs, inst);
    }

    /**
     * 解析 Agent 参数
     * 格式: key1=value1,key2=value2
     */
    private static AgentConfig parseAgentArgs(String agentArgs) {
        AgentConfig config = new AgentConfig();

        if (agentArgs == null || agentArgs.isEmpty()) {
            LOG.warn("No agent arguments provided, using default configuration");
            return config;
        }

        String[] pairs = agentArgs.split(",");
        for (String pair : pairs) {
            String[] kv = pair.split("=", 2);
            if (kv.length == 2) {
                String key = kv[0].trim();
                String value = kv[1].trim();

                switch (key) {
                    case "serviceName":
                    case "service.name":
                        config.setServiceName(value);
                        break;
                    case "config":
                    case "configFile":
                        config.setConfigFile(value);
                        break;
                    case "debug":
                        config.setDebugEnabled(Boolean.parseBoolean(value));
                        break;
                    case "samplingRate":
                        config.setSamplingRate(Double.parseDouble(value));
                        break;
                    default:
                        config.setProperty(key, value);
                }
            }
        }

        return config;
    }

    /**
     * 将 Agent JAR 添加到 Bootstrap 类加载器路径
     * 这样可以确保 ByteBuddy 等库在增强系统类时可用
     */
    private static void addSelfToBootstrapClasspath(Instrumentation inst) {
        try {
            String agentJarPath = LightAgent.class.getProtectionDomain()
                    .getCodeSource()
                    .getLocation()
                    .toURI()
                    .getPath();

            inst.appendToBootstrapClassLoaderSearch(new JarFile(agentJarPath));
            LOG.debug("Added agent jar to bootstrap classpath: " + agentJarPath);
        } catch (Exception e) {
            LOG.error("Failed to add agent jar to bootstrap classpath", e);
        }
    }

    /**
     * 异步初始化核心组件
     * 这样不会阻塞应用的主线程启动
     */
    private static void initializeAsync(AgentConfig config, Instrumentation inst, long startTime) {
        Thread initThread = new Thread(() -> {
            try {
                // 1. 完整加载配置（如果指定了配置文件）
                if (config.getConfigFile() != null) {
                    config.loadFromFile(config.getConfigFile());
                }

                // 2. 初始化核心模块
                AgentInitializer.initialize(config);

                // 初始化 exporter（core 初始化后才能注册）
                ExporterInitializer.initFromConfig(config);

                // 3. 注册所有 Instrumentation
                InstrumentationManager.getInstance().install(inst, config);

                initialized = true;

                long cost = System.currentTimeMillis() - startTime;
                LOG.info("LightAPM Agent initialized successfully in " + cost + "ms");

            } catch (Throwable t) {
                LOG.error("Failed to initialize LightAPM core components", t);
            }
        }, "lightapm-init");

        initThread.setDaemon(true);  // 设置为守护线程，不阻止 JVM 退出
        initThread.start();
    }

    /**
     * 检查 Agent 是否已完成初始化
     */
    public static boolean isInitialized() {
        return initialized;
    }

    /**
     * 获取 Agent 版本号
     */
    private static String getVersion() {
        String version = LightAgent.class.getPackage().getImplementationVersion();
        return version != null ? version : "dev";
    }
}