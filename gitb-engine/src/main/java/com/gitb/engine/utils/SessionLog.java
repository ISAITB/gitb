package com.gitb.engine.utils;

import org.slf4j.Logger;
import org.slf4j.MarkerFactory;
import org.slf4j.event.Level;

import java.util.Locale;

/**
 * Writes fixed texts to the test session log in a way that lets each destination use its own language.
 * <p>
 * The event's message is always the English text (so that the application log, and any logging configuration that
 * knows nothing of this class, stays English and consistent for monitoring). The message key and arguments are
 * attached as key-value pairs, allowing the test session appender to render the text in the session's language.
 */
public final class SessionLog {

    public static final String KEY = "gitb.msgKey";
    public static final String ARGS = "gitb.msgArgs";

    private SessionLog() {
    }

    public static void debug(Logger logger, String sessionId, String key, Object... args) {
        log(logger, Level.DEBUG, sessionId, null, key, args);
    }

    public static void info(Logger logger, String sessionId, String key, Object... args) {
        log(logger, Level.INFO, sessionId, null, key, args);
    }

    public static void warn(Logger logger, String sessionId, String key, Object... args) {
        log(logger, Level.WARN, sessionId, null, key, args);
    }

    public static void error(Logger logger, String sessionId, String key, Object... args) {
        log(logger, Level.ERROR, sessionId, null, key, args);
    }

    public static void warn(Logger logger, String sessionId, Throwable cause, String key, Object... args) {
        log(logger, Level.WARN, sessionId, cause, key, args);
    }

    public static void error(Logger logger, String sessionId, Throwable cause, String key, Object... args) {
        log(logger, Level.ERROR, sessionId, cause, key, args);
    }

    private static void log(Logger logger, Level level, String sessionId, Throwable cause, String key, Object[] args) {
        if (logger.isEnabledForLevel(level)) {
            logger.atLevel(level)
                    .addMarker(MarkerFactory.getDetachedMarker(sessionId))
                    .addKeyValue(KEY, key)
                    .addKeyValue(ARGS, args)
                    .setCause(cause)
                    .log(EngineTexts.text(Locale.ENGLISH, key, args));
        }
    }

}
