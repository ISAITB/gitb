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

package com.gitb.utils;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * Support for the translation bundles declared in test suites (TDL "translations" element).
 * <p>
 * A bundle is declared by the path of its base file (e.g. "i18n/messages.properties"). The texts for a locale are found
 * in language variants of the file, named with the Java convention ("i18n/messages_fr.properties",
 * "i18n/messages_fr_BE.properties"). The texts of a locale are resolved by overlaying, key by key, the base file, the
 * language variant and the language and country variant (in this order).
 * <p>
 * The same overlay rule applies to documentation imports marked as localised, with the difference that the first file
 * found (most specific first) is used as a whole (see {@link #localisedPaths(String, String)}).
 * <p>
 * This class is purely about names and the properties format: it never accesses a file system or repository itself.
 */
public final class TranslationBundles {

    /**
     * Prefix of the reserved resource paths that are answered by the test resource repository (gitb-ui) instead of
     * being read as files of a test suite.
     */
    public static final String RESERVED_PREFIX = "_gitb/";
    /**
     * Reserved path to request the definition file of a test suite.
     */
    public static final String RESERVED_TEST_SUITE = RESERVED_PREFIX + "testsuite";
    /**
     * Reserved path prefix to request a resolved translation bundle: "_gitb/translations/[locale]/[bundle path]".
     */
    public static final String RESERVED_TRANSLATIONS = RESERVED_PREFIX + "translations/";
    /**
     * Reserved path prefix to request a localised file: "_gitb/localised/[locale]/[file path]".
     */
    public static final String RESERVED_LOCALISED = RESERVED_PREFIX + "localised/";
    /**
     * The locale value used in reserved paths when no locale applies (only base files are considered).
     */
    public static final String NO_LOCALE = "-";
    /**
     * The header of the response with a test case's definition that tells whether the test case's test suite declares
     * suite-level translation bundles ("true" or "false"). If it is missing the test suite's definition is looked up.
     */
    public static final String SUITE_TRANSLATIONS_HEADER = "Gitb-Suite-Translations";

    /**
     * A full-value reference to a translation bundle text, e.g. "$TXT{greeting}".
     *
     * @param name The name of the bundle (the container).
     * @param key The key of the text.
     */
    public record Reference(String name, String key) {}

    private static final Pattern REFERENCE_PATTERN = Pattern.compile("^\\$([a-zA-Z][a-zA-Z\\-_0-9]*)\\{([a-zA-Z\\-._0-9]+)}$");
    private static final Pattern LANGUAGE_PATTERN = Pattern.compile("^[a-z]{2,3}$");

    private TranslationBundles() {
    }

    /**
     * Parse a value that consists exclusively of a reference to a bundle text (mixed texts are never references).
     *
     * @param value The value (may be null).
     * @return The reference, or empty if the value is not a full-value reference.
     */
    public static Optional<Reference> parseReference(String value) {
        if (value != null) {
            var matcher = REFERENCE_PATTERN.matcher(value.trim());
            if (matcher.matches()) {
                return Optional.of(new Reference(matcher.group(1), matcher.group(2)));
            }
        }
        return Optional.empty();
    }

    /**
     * Find the languages for which variants of a file exist. Only plain language codes (e.g. "fr", not "fr_BE") are
     * considered, as these are the ones that texts can be recorded for.
     *
     * @param path The path of the base file (e.g. "i18n/messages.properties").
     * @param siblingNames The names of the files next to the base file (the ones in its folder).
     * @return The language codes (sorted).
     */
    public static List<String> languages(String path, Collection<String> siblingNames) {
        var fileName = path.substring(path.lastIndexOf('/') + 1);
        var extensionStart = fileName.lastIndexOf('.');
        var prefix = ((extensionStart > 0) ? fileName.substring(0, extensionStart) : fileName) + "_";
        var suffix = (extensionStart > 0) ? fileName.substring(extensionStart) : "";
        var result = new TreeSet<String>();
        for (var name : siblingNames) {
            if (name.length() > prefix.length() + suffix.length() && name.startsWith(prefix) && name.endsWith(suffix)) {
                var language = name.substring(prefix.length(), name.length() - suffix.length());
                if (LANGUAGE_PATTERN.matcher(language).matches()) {
                    result.add(language);
                }
            }
        }
        return new ArrayList<>(result);
    }

    /**
     * Normalise a locale (language tag) to the form used in file names, e.g. "fr-BE" becomes "fr_BE".
     *
     * @param locale The locale (may be null).
     * @return The normalised locale or null if no locale applies (blank or {@link #NO_LOCALE}).
     */
    public static String normaliseLocale(String locale) {
        if (locale == null || locale.isBlank() || NO_LOCALE.equals(locale.trim())) {
            return null;
        }
        return locale.trim().replace('-', '_');
    }

    /**
     * The locales to consider for the provided one, from the most general to the most specific. For example for
     * "fr-BE" these are "fr" and "fr_BE".
     *
     * @param locale The locale (may be null).
     * @return The locales (empty if no locale applies).
     */
    public static List<String> localeChain(String locale) {
        var result = new ArrayList<String>(2);
        var normalised = normaliseLocale(locale);
        if (normalised != null) {
            int separator = normalised.indexOf('_');
            if (separator > 0) {
                result.add(normalised.substring(0, separator));
            }
            result.add(normalised);
        }
        return result;
    }

    /**
     * Get the path of the variant of a file for a given (normalised) locale, e.g. for "i18n/messages.properties" and
     * "fr_BE" this is "i18n/messages_fr_BE.properties".
     *
     * @param path The base path.
     * @param normalisedLocale The locale (as returned by {@link #localeChain(String)}).
     * @return The variant's path.
     */
    public static String variantPath(String path, String normalisedLocale) {
        int nameStart = path.lastIndexOf('/') + 1;
        int extensionStart = path.lastIndexOf('.');
        if (extensionStart > nameStart) {
            return path.substring(0, extensionStart) + "_" + normalisedLocale + path.substring(extensionStart);
        } else {
            return path + "_" + normalisedLocale;
        }
    }

    /**
     * The paths to consider for a localised file, from the most specific to the most general (the base path last).
     *
     * @param path The base path.
     * @param locale The locale (may be null).
     * @return The paths to look up in order.
     */
    public static List<String> localisedPaths(String path, String locale) {
        var chain = localeChain(locale);
        var result = new ArrayList<String>(chain.size() + 1);
        for (int i = chain.size() - 1; i >= 0; i--) {
            result.add(variantPath(path, chain.get(i)));
        }
        result.add(path);
        return result;
    }

    /**
     * Load the texts of a bundle for a locale.
     *
     * @param path The path of the bundle's base file.
     * @param locale The locale (may be null, in which case only the base file is considered).
     * @param reader The function to read a file by its path (an empty result if the file does not exist).
     * @return The texts, or an empty result if the base file does not exist.
     * @throws IOException If a file could not be read or parsed.
     */
    public static Optional<Map<String, String>> load(String path, String locale, Function<String, Optional<byte[]>> reader) throws IOException {
        var base = reader.apply(path);
        if (base.isEmpty()) {
            return Optional.empty();
        }
        var texts = new LinkedHashMap<>(parse(base.get()));
        for (var variantLocale : localeChain(locale)) {
            var variant = reader.apply(variantPath(path, variantLocale));
            if (variant.isPresent()) {
                texts.putAll(parse(variant.get()));
            }
        }
        return Optional.of(texts);
    }

    /**
     * Parse the content of a properties file (UTF-8).
     *
     * @param content The file's content.
     * @return The texts (in the order of the file).
     * @throws IOException If the content could not be parsed.
     */
    public static Map<String, String> parse(byte[] content) throws IOException {
        var result = new LinkedHashMap<String, String>();
        var properties = new Properties() {
            @Override
            public synchronized Object put(Object key, Object value) {
                // Preserve the order of the file.
                result.put(String.valueOf(key), String.valueOf(value));
                return super.put(key, value);
            }
        };
        try (var reader = new InputStreamReader(new ByteArrayInputStream(content), StandardCharsets.UTF_8)) {
            properties.load(reader);
        } catch (IllegalArgumentException e) {
            throw new IOException("Invalid translation bundle content: " + e.getMessage(), e);
        }
        return result;
    }

    /**
     * Serialise texts to the properties format (UTF-8), as understood by {@link #parse(byte[])}.
     *
     * @param texts The texts.
     * @return The content.
     */
    public static byte[] serialise(Map<String, String> texts) {
        var properties = new Properties();
        texts.forEach(properties::setProperty);
        var writer = new StringWriter();
        try {
            properties.store(writer, null);
        } catch (IOException e) {
            throw new IllegalStateException("Unable to serialise translation bundle", e);
        }
        return writer.toString().getBytes(StandardCharsets.UTF_8);
    }

}
