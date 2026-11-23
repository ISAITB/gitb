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

package com.gitb.vs.tdl.rules;

import com.gitb.core.Actor;
import com.gitb.core.Documentation;
import com.gitb.core.Metadata;
import com.gitb.tdl.Scriptlet;
import com.gitb.tdl.TestCase;
import com.gitb.tdl.TestSuite;
import com.gitb.tdl.Translations;
import com.gitb.utils.TranslationBundles;
import com.gitb.vs.tdl.Context;
import com.gitb.vs.tdl.ErrorCode;
import com.gitb.vs.tdl.ValidationReport;
import com.gitb.vs.tdl.util.TranslationDeclarations;
import com.gitb.vs.tdl.util.TranslationDeclarations.BundleFile;
import com.gitb.vs.tdl.util.TranslationDeclarations.Declared;
import com.gitb.vs.tdl.util.TranslationDeclarations.KeyStatus;
import com.gitb.vs.tdl.util.TranslationDeclarations.Layer;
import com.gitb.vs.tdl.util.TranslationDeclarations.State;
import org.apache.commons.lang3.StringUtils;

import java.nio.file.Path;
import java.util.*;

/**
 * Checks the translation bundles declared by the test suite, its test cases and scriptlets, and the references to their
 * texts from the fields that are resolved when the test suite is deployed (names, descriptions and documentation).
 * <p>
 * References from test steps and expressions are checked while checking expressions (see CheckExpressions).
 */
public class CheckTranslations extends AbstractCheck {

    private static final int MAX_KEYS_LISTED = 5;

    private Context context;
    private ValidationReport report;
    private TranslationDeclarations declarations;
    // The files from other test suites, by test suite identifier.
    private final Map<String, Set<String>> externalFiles = new TreeMap<>();
    // The languages for which variants of local bundles exist.
    private final Set<String> languages = new TreeSet<>();

    @Override
    public short getOrder() {
        // Run after the test cases have been checked (this makes sure all documentation imports have been seen).
        return 2;
    }

    @Override
    public void doCheck(Context context, ValidationReport report) {
        this.context = context;
        this.report = report;
        this.declarations = context.getTranslationDeclarations();
        if (!declarations.anyDeclared()) {
            // Nothing to check when no translation bundles are used.
            return;
        }
        TestSuite testSuite = context.getTestSuite();
        Layer suiteLayer = new Layer();
        if (testSuite != null) {
            suiteLayer = declarations.layer(testSuite.getTranslations());
            checkDeclarations(testSuite.getTranslations(), "resourceType.testSuite", testSuite.getId(), getTestSuiteLocation(context));
            checkSuiteReferences(testSuite, suiteLayer);
        }
        for (TestCase testCase: context.getTestCases().values()) {
            String location = getTestCaseLocation(testCase.getId(), context);
            checkDeclarations(testCase.getTranslations(), "resourceType.testCase", testCase.getId(), location);
            Layer testCaseLayer = declarations.layer(testCase.getTranslations());
            List<Layer> testCaseChain = List.of(testCaseLayer, suiteLayer);
            checkMetadataReferences(testCase.getMetadata(), testCaseChain, "resourceType.testCase", testCase.getId(), location);
            if (testCase.getActors() != null) {
                // Names of the test case's actors and of the built-in roles shown in the presentation.
                for (var role: testCase.getActors().getActor()) {
                    checkReference(role.getName(), testCaseChain, "resourceType.testCase", testCase.getId(), location);
                }
                checkReference(testCase.getActors().getEngineName(), testCaseChain, "resourceType.testCase", testCase.getId(), location);
                checkReference(testCase.getActors().getUserName(), testCaseChain, "resourceType.testCase", testCase.getId(), location);
                checkReference(testCase.getActors().getAdminName(), testCaseChain, "resourceType.testCase", testCase.getId(), location);
            }
            if (testCase.getScriptlets() != null) {
                for (Scriptlet scriptlet: testCase.getScriptlets().getScriptlet()) {
                    checkDeclarations(scriptlet.getTranslations(), "resourceType.scriptlet", scriptlet.getId(), location);
                }
            }
        }
        for (Map.Entry<Path, Scriptlet> entry: context.getScriptletPaths().entrySet()) {
            if (entry.getValue() != null) {
                checkDeclarations(entry.getValue().getTranslations(), "resourceType.scriptlet", entry.getValue().getId(), getResourceLocation(context, entry.getKey()));
            }
        }
        checkLocalisedDocumentation();
        checkLocalisedArtifactImports();
        for (var entry: externalFiles.entrySet()) {
            report.addItem(ErrorCode.EXTERNAL_TRANSLATION_BUNDLE_USED, getTestSuiteLocation(context), String.join(", ", entry.getValue()), entry.getKey());
        }
    }

    private void addItem(ErrorCode error, String location, String resourceTypeKey, String id, String... arguments) {
        String[] allArguments = new String[arguments.length + 2];
        allArguments[0] = report.text(resourceTypeKey);
        allArguments[1] = StringUtils.defaultString(id);
        System.arraycopy(arguments, 0, allArguments, 2, arguments.length);
        report.addItem(error, location, allArguments);
    }

    private void checkDeclarations(Translations translations, String resourceTypeKey, String id, String location) {
        for (Declared declared: declarations.declared(translations)) {
            if (declared.name().isEmpty() || !TranslationDeclarations.NAME_PATTERN.matcher(declared.name()).matches() || TranslationDeclarations.RESERVED_NAMES.contains(declared.name())) {
                addItem(ErrorCode.TRANSLATION_BUNDLE_NAME_RESERVED, location, resourceTypeKey, id, declared.name());
            }
            BundleFile file = declarations.resolve(declared);
            if (file.getState() == State.EXTERNAL) {
                externalFiles.computeIfAbsent(declared.from(), k -> new TreeSet<>()).add(declared.path());
            } else if (file.getState() == State.NOT_FOUND) {
                addItem(ErrorCode.TRANSLATION_BUNDLE_NOT_FOUND, location, resourceTypeKey, id, declared.name(), declared.path());
            } else if (file.getState() == State.INVALID) {
                addItem(ErrorCode.TRANSLATION_BUNDLE_INVALID, location, resourceTypeKey, id, declared.name(), declared.path());
            } else {
                languages.addAll(file.getVariantKeys().keySet());
                // Keys that cannot be referenced.
                Set<String> keys = new LinkedHashSet<>(file.getKeys());
                file.getVariantKeys().values().forEach(keys::addAll);
                for (String key: keys) {
                    if (!TranslationDeclarations.KEY_PATTERN.matcher(key).matches()) {
                        addItem(ErrorCode.INVALID_TRANSLATION_KEY, location, resourceTypeKey, id, declared.name(), key);
                    }
                }
                // Keys missing in language variants.
                for (var variant: file.getVariantKeys().entrySet()) {
                    List<String> missing = new ArrayList<>();
                    for (String key: file.getKeys()) {
                        if (!variant.getValue().contains(key)) {
                            missing.add(key);
                        }
                    }
                    if (!missing.isEmpty()) {
                        String listed = String.join(", ", missing.subList(0, Math.min(MAX_KEYS_LISTED, missing.size())));
                        if (missing.size() > MAX_KEYS_LISTED) {
                            listed += " (+" + (missing.size() - MAX_KEYS_LISTED) + ")";
                        }
                        addItem(ErrorCode.TRANSLATION_KEYS_MISSING_IN_LANGUAGE, location, resourceTypeKey, id, declared.name(), file.getVariantFileName(variant.getKey()), listed);
                    }
                }
            }
        }
    }

    private void checkLocalisedDocumentation() {
        if (languages.isEmpty()) {
            return;
        }
        for (String importPath: context.getLocalisedDocumentationImports()) {
            for (String language: languages) {
                Path variant = context.resolveTestSuiteResourceIfValid(TranslationBundles.variantPath(importPath, language));
                if (variant == null) {
                    report.addItem(ErrorCode.LOCALISED_DOCUMENTATION_WITHOUT_VARIANT, getTestSuiteLocation(context), report.text("resourceType.testSuite"), StringUtils.defaultString(context.getTestSuite() == null ? null : context.getTestSuite().getId()), importPath, language);
                }
            }
        }
    }

    private void checkLocalisedArtifactImports() {
        if (languages.isEmpty()) {
            return;
        }
        for (Context.LocalisedImport artifactImport: context.getLocalisedArtifactImports()) {
            for (String language: languages) {
                Path variant = context.resolveTestSuiteResourceIfValid(TranslationBundles.variantPath(artifactImport.path(), language));
                if (variant == null) {
                    addItem(ErrorCode.LOCALISED_IMPORT_WITHOUT_VARIANT, artifactImport.location(), artifactImport.resourceTypeKey(), artifactImport.resourceId(), artifactImport.path(), language);
                }
            }
        }
    }

    private void checkSuiteReferences(TestSuite testSuite, Layer suiteLayer) {
        List<Layer> chain = List.of(suiteLayer);
        String location = getTestSuiteLocation(context);
        String id = testSuite.getId();
        checkMetadataReferences(testSuite.getMetadata(), chain, "resourceType.testSuite", id, location);
        if (testSuite.getGroups() != null) {
            for (var group: testSuite.getGroups().getGroup()) {
                checkReference(group.getName(), chain, "resourceType.testSuite", id, location);
                checkReference(group.getDesc(), chain, "resourceType.testSuite", id, location);
            }
        }
        if (testSuite.getActors() != null) {
            for (Actor actor: testSuite.getActors().getActor()) {
                checkReference(actor.getName(), chain, "resourceType.testSuite", id, location);
                checkReference(actor.getDesc(), chain, "resourceType.testSuite", id, location);
                checkDocumentationReference(actor.getEndpointDocumentation(), chain, "resourceType.testSuite", id, location);
                for (var endpoint: actor.getEndpoint()) {
                    for (var parameter: endpoint.getConfig()) {
                        checkReference(parameter.getLabel(), chain, "resourceType.testSuite", id, location);
                        checkReference(parameter.getDesc(), chain, "resourceType.testSuite", id, location);
                    }
                }
            }
        }
    }

    private void checkMetadataReferences(Metadata metadata, List<Layer> chain, String resourceTypeKey, String id, String location) {
        if (metadata == null) {
            return;
        }
        checkReference(metadata.getName(), chain, resourceTypeKey, id, location);
        checkReference(metadata.getDescription(), chain, resourceTypeKey, id, location);
        checkDocumentationReference(metadata.getDocumentation(), chain, resourceTypeKey, id, location);
        if (metadata.getSpecification() != null) {
            checkReference(metadata.getSpecification().getDescription(), chain, resourceTypeKey, id, location);
        }
        if (metadata.getTags() != null) {
            for (var tag: metadata.getTags().getTag()) {
                checkReference(tag.getName(), chain, resourceTypeKey, id, location);
                checkReference(tag.getValue(), chain, resourceTypeKey, id, location);
            }
        }
    }

    private void checkDocumentationReference(Documentation documentation, List<Layer> chain, String resourceTypeKey, String id, String location) {
        if (documentation != null) {
            checkReference(documentation.getValue(), chain, resourceTypeKey, id, location);
        }
    }

    private void checkReference(String value, List<Layer> chain, String resourceTypeKey, String id, String location) {
        TranslationBundles.parseReference(value).ifPresent(reference -> {
            if (declarations.keyStatus(reference.name(), reference.key(), chain) == KeyStatus.NOT_FOUND) {
                addItem(ErrorCode.TRANSLATION_KEY_NOT_FOUND, location, resourceTypeKey, id, reference.key(), reference.name());
            }
        });
    }

}
