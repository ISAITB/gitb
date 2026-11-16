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

package com.gitb.engine.testcase;

import com.gitb.PropertyConstants;
import com.gitb.core.ErrorCode;
import com.gitb.engine.ModuleManager;
import com.gitb.exceptions.GITBEngineInternalError;
import com.gitb.repository.ITestCaseRepository;
import com.gitb.tdl.Scriptlet;
import com.gitb.tdl.Translations;
import com.gitb.types.StringType;
import com.gitb.types.TranslationMapType;
import com.gitb.utils.ErrorUtils;
import org.apache.commons.lang3.StringUtils;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * The translation bundles (TDL "translations" element) of a test session, made available as map variables
 * ({@link TranslationMapType}) in the scopes that declare them (e.g. "$TXT{key}").
 * <p>
 * Bundles follow the inheritance of scopes. For each bundle name the nearest declaration is used, falling back key by
 * key to the one of the same name that is inherited:
 * <ul>
 *     <li>Test case: the bundles of the test case, then those of its test suite.</li>
 *     <li>Scriptlet: the bundles of the scriptlet, then those of its caller (a scriptlet or the test case, at any depth),
 *     then those of the test suite. A scriptlet that declares no bundle simply inherits what its caller sees.</li>
 * </ul>
 * Declarations of the same name within one "translations" element are merged in order.
 * <p>
 * The texts are resolved by the test resource repository for the locale of the session (considering only base files if
 * the session has no locale).
 */
public class TranslationRegistry {

    private record Layer(String name, String from, String path) {}

    private final TestCaseContext context;
    private final Map<String, List<Layer>> suiteLayers = new ConcurrentHashMap<>();
    private final Map<String, Map<String, String>> bundleTexts = new ConcurrentHashMap<>();

    TranslationRegistry(TestCaseContext context) {
        this.context = context;
    }

    /**
     * Register the maps of the test case's root scope.
     *
     * @param rootScope The test case's root scope.
     */
    void registerForTestCase(TestCaseScope rootScope) {
        // Bundles of the test suite.
        var suiteMaps = build(layersOfSuite(), name -> null);
        suiteMaps.forEach((name, map) -> rootScope.createVariable(name).setValue(map));
        // Bundles of the test case, extending those of the test suite.
        var testCaseMaps = build(layersOf(context.getTestCase().getTranslations(), null), suiteMaps::get);
        testCaseMaps.forEach((name, map) -> rootScope.createVariable(name).setValue(map));
    }

    /**
     * Register the maps of a scriptlet's scope. Bundles the scriptlet declares extend the ones of the same name that its
     * caller sees. If it declares none, it inherits those of its caller.
     *
     * @param scriptletScope The scriptlet's scope.
     * @param testSuiteContext The identifier of the test suite that holds the scriptlet (null for the test suite of the test case).
     *                         This is where the scriptlet's bundles are looked up if they don't name a test suite.
     * @param scriptlet The scriptlet.
     */
    public void registerForScriptlet(TestCaseScope scriptletScope, String testSuiteContext, Scriptlet scriptlet) {
        var layers = layersOf(scriptlet.getTranslations(), testSuiteContext);
        if (!layers.isEmpty()) {
            var maps = build(layers, name -> inheritedMap(scriptletScope.getParent(), name));
            maps.forEach((name, map) -> scriptletScope.createVariable(name).setValue(map));
        }
    }

    private TranslationMapType inheritedMap(TestCaseScope callerScope, String name) {
        if (callerScope != null && callerScope.getSymbolValue(name) instanceof TranslationMapType map) {
            return map;
        }
        return null;
    }

    private List<Layer> layersOfSuite() {
        // The test suite of the test case.
        if (Boolean.FALSE.equals(context.getSuiteTranslations())) {
            // The repository told us that the test suite has no bundles: no need to look up its definition.
            return List.of();
        }
        return suiteLayers.computeIfAbsent("", key -> {
            var testSuite = repository().getTestSuite(null, context.getTestCase().getId());
            if (testSuite == null) {
                return List.of();
            }
            return layersOf(testSuite.getTranslations(), null);
        });
    }

    private List<Layer> layersOf(Translations translations, String testSuiteContext) {
        if (translations == null) {
            return List.of();
        }
        return translations.getBundle().stream()
                .map(bundle -> new Layer(bundle.getName(), (bundle.getFrom() == null)?testSuiteContext:bundle.getFrom(), bundle.getValue().trim()))
                .toList();
    }

    /**
     * Build the maps for the provided declarations (the files of a same name are merged in order).
     *
     * @param layers The declarations.
     * @param inherited The function to get the inherited map of a name (null if there is none).
     * @return The maps by name.
     */
    private Map<String, TranslationMapType> build(List<Layer> layers, Function<String, TranslationMapType> inherited) {
        var texts = new LinkedHashMap<String, Map<String, String>>();
        for (var layer : layers) {
            if (StringUtils.isBlank(layer.name()) || PropertyConstants.isBuiltInProperty(layer.name())) {
                throw new GITBEngineInternalError(ErrorUtils.errorInfo(ErrorCode.INVALID_TEST_CASE, "The translation bundle name [%s] is not valid.".formatted(StringUtils.defaultString(layer.name()))));
            }
            texts.computeIfAbsent(layer.name(), key -> new LinkedHashMap<>()).putAll(textsOf(layer));
        }
        var maps = new LinkedHashMap<String, TranslationMapType>();
        texts.forEach((name, values) -> {
            var map = new TranslationMapType(inherited.apply(name));
            values.forEach((key, value) -> map.addItem(key, new StringType(value)));
            maps.put(name, map);
        });
        return maps;
    }

    private Map<String, String> textsOf(Layer layer) {
        var cacheKey = StringUtils.defaultString(layer.from()) + "|" + StringUtils.defaultString(context.getLocale()) + "|" + layer.path();
        return bundleTexts.computeIfAbsent(cacheKey, key -> Optional.ofNullable(repository().getTranslations(layer.from(), context.getTestCase().getId(), layer.path(), context.getLocale())).orElse(Map.of()));
    }

    private ITestCaseRepository repository() {
        return ModuleManager.getInstance().getTestCaseRepository();
    }

}
