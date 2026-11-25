/*
 * Copyright (C) 2026 European Union
 *
 * Licensed under the EUPL, Version 1.2 or - as soon they will be approved by the European Commission - subsequent
 * versions of the EUPL (the "Licence"); You may not use this work except in compliance with the Licence.
 *
 * You may obtain a copy of the Licence at:
 *
 * https://interoperable-europe.ec.europa.eu/collection/eupl/eupl-text-eupl-12
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the Licence is distributed on an
 * "AS IS" basis, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the Licence for
 * the specific language governing permissions and limitations under the Licence.
 */

package com.gitb.tbs;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import static com.gitb.tbs.TdlTestHelper.runWithLocale;
import static org.junit.jupiter.api.Assertions.*;

/**
 * The texts of the test session log follow the language of the test session, whereas the application log stays in English.
 */
class SessionLogTranslationsTest extends BaseIntegrationTest {

    @BeforeAll
    static void stubAll() {
        stubTdl("cf-if-true", "tdl/cf/cf-if-true.xml");
    }

    @Test
    void sessionLogFollowsSessionLanguage() throws Exception {
        var result = runWithLocale("cf-if-true", "zz");
        var log = String.join("\n", result.logMessages());
        // Translated keys.
        assertTrue(log.contains("INFO  - [zz] Starting session"), log);
        assertTrue(log.contains("INFO  - [zz] Session finished with result [[zz] COMPLETED]"), log);
    }

    @Test
    void sessionLogInEnglishWithoutLocale() throws Exception {
        var result = runWithLocale("cf-if-true", null);
        var log = String.join("\n", result.logMessages());
        assertTrue(log.contains("INFO  - Starting session"), log);
        assertTrue(log.contains("INFO  - Session finished with result [COMPLETED]"), log);
    }

    @Test
    void applicationLogStaysEnglish() throws Exception {
        var appLogger = (Logger) LoggerFactory.getLogger("com.gitb");
        var listAppender = new ListAppender<ILoggingEvent>();
        listAppender.start();
        appLogger.addAppender(listAppender);
        try {
            runWithLocale("cf-if-true", "zz");
        } finally {
            appLogger.detachAppender(listAppender);
        }
        var messages = listAppender.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
        assertTrue(messages.stream().anyMatch(m -> m.equals("Session finished with result [COMPLETED]")), messages.toString());
        assertTrue(messages.stream().noneMatch(m -> m.contains("[zz]")), messages.toString());
    }

}
