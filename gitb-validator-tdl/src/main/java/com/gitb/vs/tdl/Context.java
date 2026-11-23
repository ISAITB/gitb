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

import com.gitb.XmlSchemaVersion;
import com.gitb.core.Actor;
import com.gitb.core.Documentation;
import com.gitb.core.TestRole;
import com.gitb.tdl.Scriptlet;
import com.gitb.tdl.TestCase;
import com.gitb.tdl.TestCaseEntry;
import com.gitb.tdl.TestSuite;
import com.gitb.utils.XMLUtils;
import com.gitb.vs.tdl.util.ResourceResolver;
import com.gitb.vs.tdl.util.TranslationDeclarations;
import com.gitb.vs.tdl.util.Utils;
import jakarta.xml.bind.JAXBContext;
import jakarta.xml.bind.JAXBException;
import org.apache.commons.lang3.StringUtils;
import org.w3c.dom.Attr;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

import javax.xml.namespace.QName;
import javax.xml.transform.stream.StreamSource;
import javax.xml.validation.Schema;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public class Context {

    private static final QName QNAME_TEST_CASE = new QName("http://www.gitb.com/tdl/v1/", "testcase");
    private static final QName QNAME_TEST_SUITE = new QName("http://www.gitb.com/tdl/v1/", "testsuite");
    private static final QName QNAME_SCRIPTLET = new QName("http://www.gitb.com/tdl/v1/", "scriptlet");
    private static final QName QNAME_ID = new QName("http://www.gitb.com/tdl/v1/", "id");

    private JAXBContext jaxbContext;
    private Schema tdlSchema;
    private Path testSuiteRootPath;
    private Path testSuiteDefinitionPath;
    private TestSuite testSuite;
    private boolean testSuiteLoaded;
    private Map<String, List<Path>> testSuitePaths;
    private Map<String, List<Path>> testCasePaths;
    private Map<Path, Scriptlet> scriptletPaths;
    private Map<Path, String> scriptletIds;
    private Integer testSuiteCount;
    private Integer testCaseCount;
    private Map<String, TestCase> testCases;
    private boolean testCasesLoaded;
    private Map<String, Actor> testSuiteActors;
    private Actor defaultActor;
    private boolean defaultActorLoaded;
    private Set<Path> resourcePaths;
    private boolean resourcePathsLoaded;
    private Set<String> testCaseIdsReferencedByTestSuite;
    private Set<Path> referencedResourcePaths;
    private Map<String, Map<String, TestRole>> testCaseActors;
    private ExternalConfiguration externalConfiguration;
    private final Set<String> customOrganisationPropertiesUsed = new TreeSet<>();
    private final Set<String> customSystemPropertiesUsed = new TreeSet<>();
    private final Set<String> customDomainParametersUsed = new TreeSet<>();
    private final Set<String> customActorParametersUsed = new TreeSet<>();
    private final Set<String> validTestCaseIds = new HashSet<>();
    private final Set<String> validScriptletIds = new HashSet<>();
    private final Set<String> localisedDocumentationImports = new TreeSet<>();
    private final Set<LocalisedImport> localisedArtifactImports = new LinkedHashSet<>();
    private TranslationDeclarations translationDeclarations;

    /**
     * A local artifact import marked as localised.
     *
     * @param path The path of the base file.
     * @param location The location to report against.
     * @param resourceTypeKey The report text key of the importing resource's type (test case or scriptlet).
     * @param resourceId The identifier of the importing resource.
     */
    public record LocalisedImport(String path, String location, String resourceTypeKey, String resourceId) {}

    /**
     * The local artifact imports (of test cases and scriptlets) that are marked as localised and were encountered so far.
     */
    public Set<LocalisedImport> getLocalisedArtifactImports() {
        return localisedArtifactImports;
    }

    /**
     * Access to the translation bundles declared in the test suite.
     */
    public TranslationDeclarations getTranslationDeclarations() {
        if (translationDeclarations == null) {
            translationDeclarations = new TranslationDeclarations(this);
        }
        return translationDeclarations;
    }

    /**
     * The (local) paths of documentation imports that are marked as localised and that were encountered so far.
     */
    public Set<String> getLocalisedDocumentationImports() {
        return localisedDocumentationImports;
    }

    public void addValidTestCaseId(String identifier) {
        validTestCaseIds.add(identifier);
    }

    public void addValidScriptletId(String identifier) {
        validScriptletIds.add(identifier);
    }

    public boolean isValidTestCaseId(String identifier) {
        return validTestCaseIds.contains(identifier);
    }

    public boolean isValidScriptletId(String identifier) {
        return validScriptletIds.contains(identifier);
    }

    public Set<Path> getReferencedResourcePaths() {
        if (referencedResourcePaths == null) {
            referencedResourcePaths = new HashSet<>();
        }
        return referencedResourcePaths;
    }

    public void setTestSuiteRootPath(Path testSuiteRootPath) {
        this.testSuiteRootPath = testSuiteRootPath;
    }

    public void setExternalConfiguration(ExternalConfiguration externalConfiguration) {
        this.externalConfiguration = externalConfiguration;
    }

    public ExternalConfiguration getExternalConfiguration() {
        return externalConfiguration;
    }

    private Path resolveTestSuiteResource(Path testSuiteRootPath, Path testSuiteDefinitionPath, String resourcePath) {
        // First attempt to resolve against the test suite root.
        Path resolvedPath = testSuiteRootPath.resolve(resourcePath);
        if (!Files.exists(resolvedPath)) {
            // If not found, attempt to resolve against the test suite definition file.
            resolvedPath = testSuiteDefinitionPath.resolveSibling(resourcePath);
        }
        if (Files.exists(resolvedPath)) {
            return resolvedPath;
        } else {
            return null;
        }
    }

    public Path resolveTestSuiteResourceIfValid(String resourcePath) {
        if (resourcePath.startsWith("/")) {
            resourcePath = resourcePath.substring(1);
        }
        Path testSuiteRootPath = getTestSuiteRootPath();
        // First resolve the resource relative to the test suite root or test suite definition file.
        Path resolvedPath = resolveTestSuiteResource(testSuiteRootPath, testSuiteDefinitionPath, resourcePath);
        if (resolvedPath == null) {
            // If not found then also consider the case that the resource path is prefixed with the test suite identifier.
            if (getTestSuite() != null && getTestSuite().getMetadata() != null) {
                String testSuiteIdentifier = getTestSuite().getId();
                if (testSuiteIdentifier != null) {
                    String testSuiteIdentifierPath = testSuiteIdentifier+"/";
                    if (resourcePath.startsWith(testSuiteIdentifierPath) && resourcePath.length() > testSuiteIdentifier.length()) {
                        String pathWithoutTestSuiteIdentifier = resourcePath.substring(testSuiteIdentifierPath.length());
                        resolvedPath = resolveTestSuiteResource(testSuiteRootPath, testSuiteDefinitionPath, pathWithoutTestSuiteIdentifier);
                    }
                }
            }
        }
        if (resolvedPath != null && !resolvedPath.normalize().startsWith(testSuiteRootPath)) {
            resolvedPath = null;
        }
        return resolvedPath;
    }

    public TestSuite getTestSuite() {
        if (!testSuiteLoaded) {
            testSuiteLoaded = true;
            if (getTestSuiteCount() == 1) {
                testSuiteDefinitionPath = getTestSuitePaths().values().iterator().next().getFirst();
                try (InputStream in = Files.newInputStream(testSuiteDefinitionPath)) {
                    testSuite = XMLUtils.unmarshal(TestSuite.class, new StreamSource(in), getJAXBContext());
                } catch (Exception e) {
                    // Ignore parsing errors.
                }
            }
        }
        return testSuite;
    }

    public Set<String> getTestCaseIdsReferencedByTestSuite() {
        if (testCaseIdsReferencedByTestSuite == null) {
            testCaseIdsReferencedByTestSuite = new HashSet<>();
            TestSuite testSuite = getTestSuite();
            if (testSuite != null) {
                List<TestCaseEntry> testCaseEntries = testSuite.getTestcase();
                if (testCaseEntries != null) {
                    for (TestCaseEntry entry: testCaseEntries) {
                        testCaseIdsReferencedByTestSuite.add(entry.getId());
                    }
                }

            }
        }
        return testCaseIdsReferencedByTestSuite;
    }
    
    public Map<String, TestCase> getTestCases() {
        if (!testCasesLoaded) {
            Set<String> referencedTestCaseIds = getTestCaseIdsReferencedByTestSuite();
            for (Map.Entry<String, List<Path>> entry: getTestCasePaths().entrySet()) {
                if (referencedTestCaseIds.contains(entry.getKey())) {
                    for (Path testCasePath: entry.getValue()) {
                        try (InputStream in = Files.newInputStream(testCasePath)) {
                            addTestCaseInternal(XMLUtils.unmarshal(TestCase.class, new StreamSource(in), getJAXBContext()));
                        } catch (Exception e) {
                            // Ignore parsing errors.
                        }
                    }
                }
            }
            if (testCases == null) {
                testCases = Collections.emptyMap();
            }
            testCasesLoaded = true;
        }
        return testCases;
    }

    private void addTestCaseInternal(TestCase testCase) {
        if (!StringUtils.isBlank(testCase.getId())) {
            if (testCases == null) {
                testCases = new HashMap<>();
            }
            testCases.put(testCase.getId(), testCase);
        }
    }

    public Integer getTestSuiteCount() {
        if (testSuiteCount == null) {
            int count = 0;
            for (List<Path> paths: getTestSuitePaths().values()) {
                count += paths.size();
            }
            testSuiteCount = count;
        }
        return testSuiteCount;
    }

    public Integer getTestCaseCount() {
        if (testCaseCount == null) {
            int count = 0;
            for (List<Path> paths: getTestCasePaths().values()) {
                count += paths.size();
            }
            testCaseCount = count;
        }
        return testCaseCount;
    }

    public Map<String, List<Path>> getTestCasePaths() {
        if (testCasePaths == null) {
            scanFiles();
        }
        return testCasePaths;
    }

    public Map<String, List<Path>> getTestSuitePaths() {
        if (testSuitePaths == null) {
            scanFiles();
        }
        return testSuitePaths;
    }

    public Map<Path, Scriptlet> getScriptletPaths() {
        if (scriptletPaths == null) {
            scanFiles();
        }
        return scriptletPaths;
    }

    private void scanFiles() {
        if (testSuiteRootPath == null) {
            throw new IllegalStateException("The test suite path is not set");
        }
        testSuitePaths = new HashMap<>();
        testCasePaths = new HashMap<>();
        resourcePaths = new HashSet<>();
        scriptletPaths = new HashMap<>();
        scriptletIds = new HashMap<>();
        scanFiles(testSuiteRootPath.toFile());
    }

    /**
     * The identifiers (read from the root element) of the scriptlet files, by path.
     */
    public Map<Path, String> getScriptletIds() {
        if (scriptletIds == null) {
            scanFiles();
        }
        return scriptletIds;
    }

    private boolean matchesQName(Element element, QName qName) {
        return qName.getLocalPart().equals(element.getLocalName())
                && qName.getNamespaceURI().equals(element.getNamespaceURI());
    }

    private String getDocumentId(Element element) {
        String id = null;
        Attr attribute = element.getAttributeNode(QNAME_ID.getLocalPart());
        if (attribute != null) {
            id = attribute.getValue();
        }
        return id;
    }

    private void scanFiles(File folder) {
        File[] files = folder.listFiles();
        if (files != null) {
            for (File file: files) {
                if (file.isDirectory()) {
                    scanFiles(file);
                } else {
                    Document document;
                    try (InputStream in = Files.newInputStream(file.toPath())) {
                        document = Utils.readAsXML(in);
                    } catch (IOException e) {
                        throw new IllegalStateException(e);
                    }
                    boolean documentIsOtherResource = true;
                    if (document != null) {
                        // XML file.
                        if (matchesQName(document.getDocumentElement(), QNAME_TEST_CASE)) {
                            // Test case.
                            String id = StringUtils.defaultString(getDocumentId(document.getDocumentElement()));
                            List<Path> paths = testCasePaths.get(id);
                            if (paths == null) {
                                paths = new ArrayList<>();
                                testCasePaths.put(id, paths);
                            }
                            paths.add(file.toPath());
                            documentIsOtherResource = false;
                        } else if (matchesQName(document.getDocumentElement(), QNAME_TEST_SUITE)) {
                            // Test suite.
                            String id = StringUtils.defaultString(getDocumentId(document.getDocumentElement()));
                            List<Path> paths = testSuitePaths.get(id);
                            if (paths == null) {
                                paths = new ArrayList<>();
                                testSuitePaths.put(id, paths);
                            }
                            paths.add(file.toPath());
                            documentIsOtherResource = false;
                        } else if (matchesQName(document.getDocumentElement(), QNAME_SCRIPTLET)) {
                            // Scriptlet.
                            scriptletIds.put(file.toPath(), StringUtils.defaultString(getDocumentId(document.getDocumentElement())));
                            try (InputStream in = Files.newInputStream(file.toPath())) {
                                scriptletPaths.put(file.toPath(), XMLUtils.unmarshal(Scriptlet.class, new StreamSource(in), getJAXBContext()));
                            } catch (Exception e) {
                                // Record path but not object.
                                scriptletPaths.put(file.toPath(), null);
                            }
                            documentIsOtherResource = false;
                        }
                    }
                    if (documentIsOtherResource) {
                        resourcePaths.add(file.toPath());
                    }
                }
            }
        }
    }

    public JAXBContext getJAXBContext() {
        if (jaxbContext == null) {
            try {
                jaxbContext = JAXBContext.newInstance(TestCase.class, TestSuite.class, Scriptlet.class);
            } catch (JAXBException e) {
                throw new IllegalStateException(e);
            }
        }
        return jaxbContext;
    }

    public Schema getTDLSchema() {
        if (tdlSchema == null) {
            // The TDL schema is fixed and is held only for the duration of this validation (nothing is cached globally).
            try (InputStream schemaStream = Thread.currentThread().getContextClassLoader().getResourceAsStream("schema/gitb_tdl.xsd")) {
                tdlSchema = XMLUtils.newSchema(new StreamSource(schemaStream), null, new ResourceResolver(), XmlSchemaVersion.VERSION_1_0, null);
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }
        return tdlSchema;
    }

    public Map<String, Actor> getTestSuiteActors() {
        if (testSuiteActors == null) {
            testSuiteActors = new HashMap<>();
            TestSuite testSuite = getTestSuite();
            if (testSuite != null && testSuite.getActors() != null && testSuite.getActors().getActor() != null) {
                for (Actor actor: testSuite.getActors().getActor()) {
                    testSuiteActors.put(actor.getId(), actor);
                }
            }
        }
        return testSuiteActors;
    }

    public Actor getDefaultActor() {
        if (!defaultActorLoaded) {
            for (Actor actor: getTestSuiteActors().values()) {
                if (actor.isDefault()) {
                    defaultActor = actor;
                }
            }
            defaultActorLoaded = true;
        }
        return defaultActor;
    }

    public Set<Path> getResourcePaths() {
        if (!resourcePathsLoaded) {
            scanFiles();
            // Consider also as plain resources any test cases that are not referenced in the test suite.
            Set<String> referencedTestCases = getTestCaseIdsReferencedByTestSuite();
            for (Map.Entry<String, List<Path>> entry: getTestCasePaths().entrySet()) {
                if (!referencedTestCases.contains(entry.getKey())) {
                    resourcePaths.addAll(entry.getValue());
                }
            }
            resourcePathsLoaded = true;
        }
        return resourcePaths;
    }

    public Path getTestSuiteRootPath() {
        return testSuiteRootPath;
    }

    public Map<String, Map<String, TestRole>> getTestCaseActors() {
        if (testCaseActors == null) {
            testCaseActors = new HashMap<>();
            for (Map.Entry<String, TestCase> entry: getTestCases().entrySet()) {
                Map<String, TestRole> roleMap = new HashMap<>();
                if (entry.getValue().getActors() != null && entry.getValue().getActors().getActor() != null) {
                    for (TestRole role: entry.getValue().getActors().getActor()) {
                        roleMap.put(role.getId(), role);
                    }
                }
                testCaseActors.put(entry.getKey(), roleMap);
            }
        }
        return testCaseActors;
    }

    public void validateDocumentation(Documentation documentation, BiConsumer<String, String> referenceAndEmbeddedFunction, Consumer<String> resourceNotFoundFunction) {
        if (documentation != null) {
            boolean hasDocumentationReference = documentation.getImport() != null && !documentation.getImport().isBlank();
            boolean hasDocumentationEmbedded = documentation.getValue() != null && !documentation.getValue().isBlank();
            if (hasDocumentationReference && hasDocumentationEmbedded) {
                referenceAndEmbeddedFunction.accept(documentation.getImport(), documentation.getValue());
            } else if (hasDocumentationReference) {
                if (StringUtils.isBlank(documentation.getFrom()) || documentation.getFrom().equals(getTestSuite().getId())) {
                    // Local documentation lookup.
                    if (documentation.isLocalised()) {
                        localisedDocumentationImports.add(documentation.getImport());
                    }
                    Path resolvedPath = resolveTestSuiteResourceIfValid(documentation.getImport());
                    if (resolvedPath == null) {
                        resourceNotFoundFunction.accept(documentation.getImport());
                    } else {
                        getReferencedResourcePaths().add(resolvedPath.toAbsolutePath());
                    }
                }
            }
        }
    }

    public void recordCustomOrganisationProperty(String name) {
        customOrganisationPropertiesUsed.add(name);
    }

    public Set<String> getCustomOrganisationPropertiesUsed() {
        return customOrganisationPropertiesUsed;
    }

    public void recordCustomSystemProperty(String name) {
        customSystemPropertiesUsed.add(name);
    }

    public Set<String> getCustomSystemPropertiesUsed() {
        return customSystemPropertiesUsed;
    }

    public void recordCustomDomainParameter(String name) {
        customDomainParametersUsed.add(name);
    }

    public void recordCustomActorParameter(String name) {
        customActorParametersUsed.add(name);
    }

    public Set<String> getCustomDomainParametersUsed() {
        return customDomainParametersUsed;
    }

    public Set<String> getCustomActorParametersUsed() {
        return customActorParametersUsed;
    }
}
