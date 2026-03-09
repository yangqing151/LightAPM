package io.lightapm.core.logging;

import java.io.PrintStream;
import java.text.SimpleDateFormat;
import java.util.Date;

/**
 * 极简日志实现，无外部依赖
 */
public class AgentLogger {

    private final String name;
    private static boolean debugEnabled = false;
    private static final PrintStream OUT = System.out;
    private static final PrintStream ERR = System.err;

    private AgentLogger(String name) {
        this.name = name;
    }

    public static AgentLogger getLogger(Class<?> clazz) {
        return new AgentLogger(clazz.getSimpleName());
    }

    public static void setDebugEnabled(boolean enabled) {
        debugEnabled = enabled;
    }

    public void debug(String msg) {
        if (debugEnabled) {
            log("DEBUG", msg, OUT);
        }
    }

    public void info(String msg) {
        log("INFO", msg, OUT);
    }

    public void warn(String msg) {
        log("WARN", msg, OUT);
    }

    public void error(String msg) {
        log("ERROR", msg, ERR);
    }

    public void error(String msg, Throwable t) {
        log("ERROR", msg, ERR);
        if (debugEnabled && t != null) {
            t.printStackTrace(ERR);
        }
    }

    private void log(String level, String msg, PrintStream out) {
        StringBuilder sb = new StringBuilder();
        sb.append(timestamp()).append(" [").append(level).append("] ");
        sb.append("[").append(name).append("] ");
        sb.append(msg);
        out.println(sb.toString());
    }

    private String timestamp() {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS").format(new Date());
    }
}