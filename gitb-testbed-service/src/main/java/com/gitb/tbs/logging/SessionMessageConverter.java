package com.gitb.tbs.logging;

import ch.qos.logback.classic.pattern.ClassicConverter;
import ch.qos.logback.classic.spi.ILoggingEvent;
import com.gitb.engine.utils.EngineTexts;
import com.gitb.engine.utils.SessionLog;

/**
 * Renders the message of a log event for the test session log: texts logged via {@link SessionLog} are rendered in the
 * language of the test session, any other message is rendered as is.
 */
public class SessionMessageConverter extends ClassicConverter {

    @Override
    public String convert(ILoggingEvent event) {
        String key = null;
        Object[] args = null;
        var keyValuePairs = event.getKeyValuePairs();
        if (keyValuePairs != null) {
            for (var pair : keyValuePairs) {
                if (SessionLog.KEY.equals(pair.key) && pair.value instanceof String s) {
                    key = s;
                } else if (SessionLog.ARGS.equals(pair.key) && pair.value instanceof Object[] a) {
                    args = a;
                }
            }
        }
        var markers = event.getMarkerList();
        if (key != null && markers != null && !markers.isEmpty()) {
            return EngineTexts.text(EngineTexts.locale(markers.getFirst().getName()), key, args);
        }
        return event.getFormattedMessage();
    }

}
