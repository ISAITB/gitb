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

import org.junit.jupiter.api.Test;

import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.TreeSet;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The translations of the Xerces XML Schema messages (provided in gitb-core; the English ones are those of the Xerces
 * jar) must be written as Xerces expects. Xerces only runs java.text.MessageFormat on a message that is reported with
 * arguments ({0}, {1}...), so, following the English text:
 * <ul>
 *     <li>a message with arguments is a MessageFormat pattern: an apostrophe is written as two apostrophes and literal
 *     braces are quoted ('{'name'}'). A pattern that is not valid makes Xerces report a "format failed" message, and a
 *     single apostrophe silently swallows the text that follows;</li>
 *     <li>a message without arguments is shown as is: no doubled apostrophes and no quoted braces.</li>
 * </ul>
 */
class XercesMessageBundlesTest {

    private static final String BUNDLE = "org.apache.xerces.impl.msg.XMLSchemaMessages";
    private static final ResourceBundle.Control NO_FALLBACK = ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES);
    private static final List<String> LANGUAGES = List.of("bg", "cs", "da", "de", "el", "es", "et", "fi", "fr", "ga", "hr", "hu",
            "it", "lt", "lv", "mt", "nl", "pl", "pt", "ro", "sk", "sl", "sv");
    private static final Pattern ARGUMENT = Pattern.compile("\\{\\d+}");
    private static final Pattern MARKER = Pattern.compile("@(\\d+)@");
    // A double quote between two letters is an apostrophe that was not converted (l"element instead of l''element).
    private static final Pattern STRAY_QUOTE = Pattern.compile("\\p{L}\"\\p{L}");

    @Test
    void translationsAreWrittenAsXercesExpectsThem() {
        var english = ResourceBundle.getBundle(BUNDLE, Locale.ENGLISH, NO_FALLBACK);
        var problems = new ArrayList<String>();
        for (var language : LANGUAGES) {
            var bundle = ResourceBundle.getBundle(BUNDLE, Locale.forLanguageTag(language), NO_FALLBACK);
            for (var key : bundle.keySet()) {
                var pattern = bundle.getString(key);
                var reference = english.containsKey(key) ? english.getString(key) : pattern;
                var withArguments = ARGUMENT.matcher(reference).find();
                var prefix = language + " " + key + ": ";
                if (STRAY_QUOTE.matcher(pattern).find()) {
                    problems.add(prefix + "double quote used as apostrophe: " + pattern);
                }
                if (withArguments) {
                    try {
                        var translated = markedArguments(pattern);
                        var expected = markedArguments(reference);
                        if (!translated.equals(expected)) {
                            problems.add(prefix + "arguments " + translated + " instead of " + expected + " (an unquoted apostrophe swallows text): " + pattern);
                        }
                    } catch (IllegalArgumentException e) {
                        problems.add(prefix + "invalid pattern (" + e.getMessage() + "): " + pattern);
                    }
                } else if (pattern.contains("''") || pattern.contains("'{'") || pattern.contains("'}'") || pattern.contains("{\"")) {
                    problems.add(prefix + "message shown as is but written as a pattern: " + pattern);
                }
            }
        }
        assertTrue(problems.isEmpty(), problems.size() + " problem(s):\n" + String.join("\n", problems));
    }

    /**
     * The arguments that appear in the text of a message once formatted (each one is replaced by a marker).
     */
    private static TreeSet<Integer> markedArguments(String pattern) {
        var arguments = new Object[10];
        for (int i = 0; i < arguments.length; i++) {
            arguments[i] = "@" + i + "@";
        }
        var found = new TreeSet<Integer>();
        var matcher = MARKER.matcher(new MessageFormat(pattern).format(arguments));
        while (matcher.find()) {
            found.add(Integer.valueOf(matcher.group(1)));
        }
        return found;
    }

}
