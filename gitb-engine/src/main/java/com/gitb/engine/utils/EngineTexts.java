package com.gitb.engine.utils;

import com.gitb.engine.SessionManager;
import com.gitb.engine.testcase.TestCaseContext;
import org.apache.commons.lang3.StringUtils;

import java.text.MessageFormat;
import java.util.Locale;
import java.util.MissingResourceException;
import java.util.ResourceBundle;

/**
 * Texts produced by the built-in handlers and the engine itself, localised by the session's locale.
 * <p>
 * The bundle is loaded with a control that never falls back to the JVM's default locale: a language without a
 * bundle uses the base (English) file, whatever the language of the machine running gitb-srv.
 */
public final class EngineTexts {

    private static final String BUNDLE = "com.gitb.i18n.engine-messages";
    private static final ResourceBundle.Control CONTROL = ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES);

    private EngineTexts() {
    }

    /**
     * An argument of a text that is itself a key, resolved in the same locale as the text that contains it (e.g. a
     * status word within a sentence).
     */
    public record Localised(String key, Object... args) {
    }

    /**
     * The locale of a test session, or English if the session has none (or is unknown).
     */
    public static Locale locale(String sessionId) {
        if (sessionId != null) {
            var context = SessionManager.getInstance().getContext(sessionId);
            if (context != null) {
                return locale(context);
            }
        }
        return Locale.ENGLISH;
    }

    public static Locale locale(TestCaseContext context) {
        var tag = context == null ? null : StringUtils.trimToNull(context.getLocale());
        if (tag != null) {
            var locale = Locale.forLanguageTag(tag.replace('_', '-'));
            if (!locale.getLanguage().isEmpty()) {
                return locale;
            }
        }
        return Locale.ENGLISH;
    }

    /**
     * The text for a key in the given locale, or the key itself if it is not defined.
     */
    public static String text(Locale locale, String key, Object... args) {
        String pattern;
        try {
            pattern = ResourceBundle.getBundle(BUNDLE, locale == null ? Locale.ENGLISH : locale, CONTROL).getString(key);
        } catch (MissingResourceException e) {
            return key;
        }
        var effectiveLocale = locale == null ? Locale.ENGLISH : locale;
        if (args == null || args.length == 0) {
            // Still run through MessageFormat so that quote escaping behaves the same with and without arguments.
            return new MessageFormat(pattern, effectiveLocale).format(new Object[0]);
        }
        var resolvedArgs = new Object[args.length];
        for (int i = 0; i < args.length; i++) {
            resolvedArgs[i] = args[i] instanceof Localised l ? text(effectiveLocale, l.key(), l.args()) : args[i];
        }
        return new MessageFormat(pattern, effectiveLocale).format(resolvedArgs);
    }

    /**
     * The text for a key in the given locale, or the provided default if the key is not defined.
     */
    public static String textOrDefault(Locale locale, String key, String defaultValue) {
        var text = text(locale, key);
        return key.equals(text) ? defaultValue : text;
    }

    /**
     * The text for a key in the session's locale.
     */
    public static String text(String sessionId, String key, Object... args) {
        return text(locale(sessionId), key, args);
    }

}
