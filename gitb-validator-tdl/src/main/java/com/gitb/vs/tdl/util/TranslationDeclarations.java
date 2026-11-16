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

package com.gitb.vs.tdl.util;

import com.gitb.tdl.Translations;
import com.gitb.utils.TranslationBundles;
import com.gitb.vs.tdl.Context;
import org.apache.commons.lang3.StringUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Access to the translation bundles ("translations" elements) declared by a test suite, its test cases and scriptlets.
 * <p>
 * Only bundles whose files are part of the test suite archive are loaded. Bundles taken from other test suites
 * (via "from") are reported as external and never assumed to define or lack any key.
 */
public class TranslationDeclarations {

    /**
     * The pattern the name of a bundle needs to match to be used in a reference.
     */
    public static final Pattern NAME_PATTERN = Pattern.compile("^[a-zA-Z][a-zA-Z\\-_0-9]*$");
    /**
     * The pattern the key of a text needs to match to be used in a reference.
     */
    public static final Pattern KEY_PATTERN = Pattern.compile("^[a-zA-Z\\-._0-9]+$");
    /**
     * Names that are built-in variables of a test session.
     */
    public static final Set<String> RESERVED_NAMES = Set.of(Utils.ACTOR_MAP, Utils.DOMAIN_MAP, Utils.ORGANISATION_MAP, Utils.SYSTEM_MAP, Utils.SESSION_MAP, Utils.STEP_SUCCESS, Utils.STEP_STATUS, Utils.TEST_SUCCESS);

    public enum State {
        /** The base file was found and read. */
        OK,
        /** The base file could not be found. */
        NOT_FOUND,
        /** The base file could not be read as a properties file. */
        INVALID,
        /** The file belongs to another test suite and is not available for checking. */
        EXTERNAL
    }

    public enum KeyStatus {
        /** The key is defined by a bundle of the chain (the nearest one or, through the fallback, an outer one). */
        FOUND,
        /** The key is defined nowhere in the chain. */
        NOT_FOUND,
        /** It cannot be determined (an external or unreadable file, or no declaration of the name). */
        UNKNOWN
    }

    /**
     * A bundle as declared in a "translations" element.
     */
    public record Declared(String name, String from, String path) {}

    /**
     * The content of a declared bundle.
     */
    public static class BundleFile {

        private State state;
        private String fileName;
        private final Set<String> keys = new LinkedHashSet<>();
        private final Map<String, Set<String>> variantKeys = new TreeMap<>();
        private final Map<String, String> variantFileNames = new HashMap<>();

        public State getState() {
            return state;
        }

        /** The keys of the base file. */
        public Set<String> getKeys() {
            return keys;
        }

        /** The keys of the language variants, by language. */
        public Map<String, Set<String>> getVariantKeys() {
            return variantKeys;
        }

        /** The path of the variant file for a language, as it would be declared. */
        public String getVariantFileName(String language) {
            return variantFileNames.get(language);
        }
    }

    /**
     * The bundles declared by one artefact (test suite, test case or scriptlet), by name.
     */
    public static class Layer {

        private final Map<String, List<Declared>> byName = new LinkedHashMap<>();

        public boolean declares(String name) {
            return byName.containsKey(name);
        }

        public Set<String> names() {
            return byName.keySet();
        }

        public List<Declared> get(String name) {
            return byName.getOrDefault(name, List.of());
        }
    }

    private final Context context;
    private final Map<String, BundleFile> cache = new HashMap<>();
    private Boolean anyDeclared;

    public TranslationDeclarations(Context context) {
        this.context = context;
    }

    public List<Declared> declared(Translations translations) {
        List<Declared> result = new ArrayList<>();
        if (translations != null) {
            for (var bundle: translations.getBundle()) {
                result.add(new Declared(StringUtils.trimToEmpty(bundle.getName()), StringUtils.trimToNull(bundle.getFrom()), StringUtils.trimToEmpty(bundle.getValue())));
            }
        }
        return result;
    }

    public Layer layer(Translations translations) {
        var layer = new Layer();
        for (var declared: declared(translations)) {
            layer.byName.computeIfAbsent(declared.name(), k -> new ArrayList<>()).add(declared);
        }
        return layer;
    }

    /**
     * Whether the bundle is taken from another test suite.
     */
    public boolean isExternal(Declared declared) {
        if (declared.from() == null) {
            return false;
        }
        var suite = context.getTestSuite();
        return suite == null || !declared.from().equals(suite.getId());
    }

    public BundleFile resolve(Declared declared) {
        return cache.computeIfAbsent(declared.from() + "|" + declared.path(), k -> load(declared));
    }

    private BundleFile load(Declared declared) {
        var file = new BundleFile();
        if (isExternal(declared)) {
            file.state = State.EXTERNAL;
            return file;
        }
        Path resolved = declared.path().isEmpty() ? null : context.resolveTestSuiteResourceIfValid(declared.path());
        if (resolved == null || !Files.isRegularFile(resolved)) {
            file.state = State.NOT_FOUND;
            return file;
        }
        try {
            file.keys.addAll(TranslationBundles.parse(Files.readAllBytes(resolved)).keySet());
        } catch (IOException | RuntimeException e) {
            file.state = State.INVALID;
            return file;
        }
        file.state = State.OK;
        file.fileName = resolved.getFileName().toString();
        // Language variants (next to the base file).
        List<String> siblingNames = new ArrayList<>();
        try (Stream<Path> siblings = Files.list(resolved.getParent())) {
            siblings.forEach(sibling -> siblingNames.add(sibling.getFileName().toString()));
        } catch (IOException e) {
            // Ignore - no variants will be checked.
        }
        for (var language: TranslationBundles.languages(file.fileName, siblingNames)) {
            var variantName = TranslationBundles.variantPath(file.fileName, language);
            try {
                file.variantKeys.put(language, TranslationBundles.parse(Files.readAllBytes(resolved.resolveSibling(variantName))).keySet());
                file.variantFileNames.put(language, TranslationBundles.variantPath(declared.path(), language));
            } catch (IOException | RuntimeException e) {
                // An unreadable variant is ignored.
            }
        }
        return file;
    }

    /**
     * Whether any translation bundle is declared by the test suite, its test cases or any scriptlet. When none is
     * declared all translation-related checks can be skipped.
     */
    public boolean anyDeclared() {
        if (anyDeclared == null) {
            var testSuite = context.getTestSuite();
            boolean declared = testSuite != null && hasBundles(testSuite.getTranslations());
            if (!declared) {
                for (var testCase: context.getTestCases().values()) {
                    if (hasBundles(testCase.getTranslations())) {
                        declared = true;
                        break;
                    }
                    if (testCase.getScriptlets() != null && testCase.getScriptlets().getScriptlet().stream().anyMatch(s -> hasBundles(s.getTranslations()))) {
                        declared = true;
                        break;
                    }
                }
            }
            if (!declared) {
                declared = context.getScriptletPaths().values().stream().anyMatch(s -> s != null && hasBundles(s.getTranslations()));
            }
            anyDeclared = declared;
        }
        return anyDeclared;
    }

    private static boolean hasBundles(Translations translations) {
        return translations != null && !translations.getBundle().isEmpty();
    }

    /**
     * Determine whether a key is defined by the bundles of a name, looking at the declarations from the nearest layer
     * to the outermost one (a key missing in the nearest bundle is taken from an outer one of the same name).
     *
     * @param name The name of the bundle.
     * @param key The key.
     * @param chain The layers, nearest first.
     */
    public KeyStatus keyStatus(String name, String key, List<Layer> chain) {
        boolean declared = false;
        boolean unknown = false;
        for (var layer: chain) {
            if (layer != null && layer.declares(name)) {
                declared = true;
                for (var bundle: layer.get(name)) {
                    var file = resolve(bundle);
                    if (file.state != State.OK) {
                        unknown = true;
                    } else if (file.keys.contains(key)) {
                        return KeyStatus.FOUND;
                    }
                }
            }
        }
        // Nothing can be said if the name is not declared or if some of its files cannot be checked.
        return (declared && !unknown) ? KeyStatus.NOT_FOUND : KeyStatus.UNKNOWN;
    }

}
