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

package com.gitb.vs.tdl;

import com.gitb.engine.utils.EngineTexts;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.MessageFormat;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Checks, for every built-in language, the bundles of gitb-srv's own texts ("engine-messages" and the TDL validator's
 * "tdl-messages"): the language file exists, has exactly the keys of the English reference, every text is a valid
 * MessageFormat pattern that can be formatted, and the texts really come from the language's file at run time.
 * <p>
 * The static syntax check of the same files is made by "npm run i18n:check"; this test proves the JVM can load and format them.
 */
class ServerBundlesTest {

    private static final String[] LANGUAGES = {"bg", "cs", "da", "de", "el", "es", "et", "fi", "fr", "ga", "hr", "hu", "it", "lt", "lv", "mt", "nl", "pl", "pt", "ro", "sk", "sl", "sv"};
    private static final String ENGINE = "/com/gitb/i18n/engine-messages";
    private static final String TDL = "/com/gitb/vs/tdl/tdl-messages";
    private static final Object[] ARGUMENTS = {"a0", "a1", "a2", "a3", "a4", "a5", "a6", "a7"};

    private static Map<String, String> load(String path) throws IOException {
        try (InputStream in = ServerBundlesTest.class.getResourceAsStream(path)) {
            assertNotNull(in, "Missing bundle " + path);
            var properties = new Properties();
            properties.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            var texts = new TreeMap<String, String>();
            properties.forEach((key, value) -> texts.put(String.valueOf(key), String.valueOf(value)));
            return texts;
        }
    }

    private static void checkFormats(String bundle, String language, Locale locale, Map<String, String> texts) {
        texts.forEach((key, pattern) -> {
            String formatted;
            try {
                formatted = new MessageFormat(pattern, locale).format(ARGUMENTS);
            } catch (IllegalArgumentException e) {
                throw new AssertionError(bundle + "_" + language + ": [" + key + "] is not a valid pattern: " + e.getMessage(), e);
            }
            assertFalse(formatted.contains("{") || formatted.contains("}"), bundle + "_" + language + ": [" + key + "] leaves a brace after formatting: " + formatted);
            assertFalse(formatted.isBlank(), bundle + "_" + language + ": [" + key + "] is empty");
        });
    }

    @Test
    void engineMessagesExistAndFormatInEveryLanguage() throws IOException {
        var english = load(ENGINE + ".properties");
        checkFormats("engine-messages", "en", Locale.ENGLISH, english);
        for (var language : LANGUAGES) {
            var texts = load(ENGINE + "_" + language + ".properties");
            assertEquals(english.keySet(), texts.keySet(), "engine-messages_" + language + " does not have the keys of the English reference");
            var locale = Locale.forLanguageTag(language);
            checkFormats("engine-messages", language, locale, texts);
            // Loaded from the language's own file at run time.
            assertEquals(new MessageFormat(texts.get("interaction.defaultTitle"), locale).format(new Object[0]), EngineTexts.text(locale, "interaction.defaultTitle"), language);
        }
    }

    @Test
    void tdlMessagesExistAndFormatInEveryLanguage() throws IOException {
        var english = load(TDL + ".properties");
        checkFormats("tdl-messages", "en", Locale.ENGLISH, english);
        for (var language : LANGUAGES) {
            var texts = load(TDL + "_" + language + ".properties");
            assertEquals(english.keySet(), texts.keySet(), "tdl-messages_" + language + " does not have the keys of the English reference");
            var locale = Locale.forLanguageTag(language);
            checkFormats("tdl-messages", language, locale, texts);
            // Loaded from the language's own file at run time.
            assertEquals(texts.get("resourceType.testCase"), ErrorCode.text(locale, "resourceType.testCase"), language);
            var message = ErrorCode.MULTIPLE_TEST_SUITES_FOUND.getMessage(locale, "2");
            assertEquals("[TDL-003] " + new MessageFormat(texts.get("MULTIPLE_TEST_SUITES_FOUND"), locale).format(new Object[]{"2"}), message, language);
        }
    }

}
