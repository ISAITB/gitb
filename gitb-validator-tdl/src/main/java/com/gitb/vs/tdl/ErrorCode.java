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

import java.text.MessageFormat;
import java.util.Arrays;
import java.util.Locale;
import java.util.MissingResourceException;
import java.util.ResourceBundle;

import static com.gitb.vs.tdl.ErrorLevel.*;

public enum ErrorCode {

    INVALID_ZIP_ARCHIVE("TDL-001", ERROR),
    NO_TEST_SUITE_FOUND("TDL-002", ERROR),
    MULTIPLE_TEST_SUITES_FOUND("TDL-003", ERROR),
    DUPLICATE_TEST_CASE_ID("TDL-004", ERROR),
    // Deprecated, given that only one test suite can be present.
//    DUPLICATE_TEST_SUITE_ID(                            "TDL-005", "Multiple test suites found with ID [%s].", ERROR),
    INVALID_TEST_SUITE_SYNTAX("TDL-006", ERROR),
    INVALID_TEST_CASE_SYNTAX("TDL-007", ERROR),
    NO_TEST_CASE_FOUND("TDL-008", INFO),
    INVALID_TEST_CASE_REFERENCE("TDL-009", ERROR),
    INVALID_TEST_CASE_PREREQUISITE("TDL-010", ERROR),
    INVALID_ACTOR_ID_REFERENCED_IN_TEST_CASE("TDL-011", ERROR, true),
    NO_SUT_DEFINED_IN_TEST_CASE("TDL-012", ERROR, true),
    TEST_CASE_REFERENCES_ACTOR_MULTIPLE_TIMES("TDL-013", ERROR, true),
    TEST_SUITE_DEFINES_ACTOR_MULTIPLE_TIMES("TDL-014", ERROR),
    ACTOR_NOT_REFERENCED_IN_TEST_CASES("TDL-015", WARNING),
    INVALID_EXTERNAL_ACTOR_REFERENCE("TDL-016", ERROR),
    INVALID_EXTERNAL_PARAMETER_REFERENCE("TDL-017", WARNING),
    TEST_CASE_NOT_REFERENCED("TDL-018", WARNING),
    DEFAULT_ACTOR_NOT_REFERENCED_IN_TEST_CASES_AS_SUT("TDL-019", WARNING),
    INVALID_TEST_CASE_IMPORT("TDL-020", ERROR, true),
    // Deprecated since the possibility to import external resources and the use of variable expressions.
//    UNUSED_RESOURCE(                                    "TDL-021", "Resource [%s] is included in the test suite archive but is never used.", WARNING),
    INVALID_EMBEDDED_MESSAGING_HANDLER_REFERENCE("TDL-022", ERROR, true),
    INVALID_EMBEDDED_PROCESSING_HANDLER_REFERENCE("TDL-023", ERROR, true),
    INVALID_EMBEDDED_VALIDATION_HANDLER_REFERENCE("TDL-024", ERROR, true),
    INVALID_TX_REFERENCE_FOR_MESSAGING_END("TDL-025", ERROR, true),
    INVALID_TX_REFERENCE_FOR_PROCESSING_END("TDL-026", ERROR, true),
    INVALID_TX_REFERENCE_FOR_MESSAGING_STEP("TDL-027", ERROR, true),
    INVALID_TX_REFERENCE_FOR_PROCESSING_STEP("TDL-028", ERROR, true),
    MESSAGING_STEP_OUTSIDE_TX("TDL-029", ERROR, true),
    PROCESSING_STEP_OUTSIDE_TX("TDL-030", ERROR, true),
    MESSAGING_TX_END_WITHOUT_START("TDL-031", ERROR, true),
    PROCESSING_TX_END_WITHOUT_START("TDL-032", ERROR, true),
    INVALID_ACTOR_REFERENCE_IN_STEP("TDL-033", ERROR, true),
    REFERENCED_ACTOR_IN_STEP_HAS_UNEXPECTED_ROLE("TDL-034", ERROR, true),
    INVALID_ENCODING("TDL-035", ERROR, true),
    INVALID_DATA_TYPE_REFERENCE("TDL-036", ERROR, true),
    INVALID_SCRIPTLET_REFERENCE("TDL-037", ERROR, true),
    UNUSED_SCRIPTLET("TDL-038", WARNING),

    INVALID_VARIABLE_REFERENCE("TDL-039", ERROR, true),
    VARIABLE_NOT_IN_SCOPE("TDL-040", ERROR, true),
    SIMPLE_VARIABLE_REFERENCED_AS_CONTAINER("TDL-041", ERROR, true),
    INVALID_EXPRESSION("TDL-042", ERROR, true),
    UNEXPECTED_HANDLER_INPUT("TDL-043", WARNING, true),
    MISSING_HANDLER_INPUT("TDL-044", ERROR, true),
    UNEXPECTED_HANDLER_CONFIG("TDL-045", WARNING, true),
    MISSING_HANDLER_CONFIG("TDL-046", ERROR, true),
    INVALID_PROCESSING_HANDLER_OPERATION("TDL-047", ERROR, true),

    DUPLICATE_SCRIPTLET_ID("TDL-048", ERROR),

    MISSING_LIST_CONTAINED_TYPE("TDL-049", WARNING, true),
    MISSING_INTERACTION_OPTIONS("TDL-050", WARNING, true),
    INTERACTION_OPTIONS_FOR_NON_STRING_INPUT("TDL-051", WARNING, true),
    INTERACTION_OPTIONS_AND_LABELS_MISMATCH("TDL-052", ERROR, true),
    INTERACTION_OPTIONS_SINGLE_OPTION("TDL-053", WARNING, true),
    MISSING_TX_AND_HANDLER_FOR_PROCESSING_STEP("TDL-054", ERROR, true),
    MESSAGING_TX_NOT_CLOSED("TDL-055", WARNING, true),
    PROCESSING_TX_NOT_CLOSED("TDL-056", WARNING, true),
    MESSAGING_TX_NOT_USED("TDL-057", WARNING, true),
    PROCESSING_TX_NOT_USED("TDL-058", WARNING, true),
//    DOUBLE_HANDLER_DEFINITION(                          "TDL-059", "%s [%s] in step %s defines both a transaction reference [%s] and a handler [%s].", ERROR, true),
    VALUE_OF_MAP_VARIABLE_WITHOUT_NAME_OR_TYPE("TDL-060", ERROR, true),
    VALUE_OF_NON_MAP_VARIABLE_WITH_NAME_OR_TYPE("TDL-061", WARNING, true),
    MULTIPLE_VALUES_FOR_PRIMITIVE_VARIABLE("TDL-062", ERROR, true),

    POTENTIALLY_INVALID_ORGANISATION_VARIABLE("TDL-063", INFO),
    POTENTIALLY_INVALID_SYSTEM_VARIABLE("TDL-064", INFO),
    TEST_SUITE_DOCUMENTATION_BOTH_AS_VALUE_AND_IMPORT("TDL-065", WARNING),
    TEST_SUITE_DOCUMENTATION_REFERENCE_INVALID("TDL-066", ERROR),
    TEST_CASE_DOCUMENTATION_BOTH_AS_VALUE_AND_IMPORT("TDL-067", WARNING, true),
    TEST_CASE_DOCUMENTATION_REFERENCE_INVALID("TDL-068", ERROR, true),
    TEST_STEP_DOCUMENTATION_BOTH_AS_VALUE_AND_IMPORT("TDL-069", WARNING, true),
    TEST_STEP_DOCUMENTATION_REFERENCE_INVALID("TDL-070", ERROR, true),

    DUPLICATE_ENDPOINT_NAME("TDL-071", ERROR),
    DUPLICATE_PARAMETER_NAME("TDL-072", ERROR),
    PARAMETER_PREREQUISITE_VALUE_NOT_ALLOWED("TDL-073", ERROR),
    INVALID_PARAMETER_PREREQUISITE("TDL-074", ERROR),
    INVALID_PARAMETER_PREREQUISITE_SELF("TDL-075", ERROR),
    PARAMETER_PREREQUISITE_WITHOUT_EXPECTED_VALUE("TDL-076", ERROR),
    PARAMETER_PREREQUISITE_VALUE_WITHOUT_PREREQUISITE("TDL-077", WARNING),
    PARAMETER_ALLOWED_VALUES_DUPLICATE_VALUE("TDL-078", WARNING),
    PARAMETER_ALLOWED_VALUES_DUPLICATE_VALUE_LABEL("TDL-079", WARNING),
    PARAMETER_ALLOWED_VALUES_AND_LABELS_MISMATCH("TDL-080", ERROR),
    PARAMETER_ALLOWED_VALUE_LABELS_WITHOUT_VALUES("TDL-081", WARNING),

    INVALID_SCRIPTLET_SYNTAX("TDL-082", ERROR),
    SCRIPTLET_REFERENCE_DID_NOT_MATCH_SCRIPTLET("TDL-083", ERROR, true),
    UNEXPECTED_SCRIPTLET_INPUT("TDL-084", ERROR, true),
    MISSING_SCRIPTLET_INPUT("TDL-085", ERROR, true),
    DUPLICATE_OUTPUT("TDL-086", WARNING, true),
    UNEXPECTED_SCRIPTLET_OUTPUT("TDL-087", WARNING, true),
    EXTERNAL_SCRIPTLET_USED("TDL-088", INFO),
    EXTERNAL_STATIC_IMPORT_USED("TDL-089", INFO),
    EXTERNAL_DYNAMIC_IMPORT_USED("TDL-090", INFO),
    DUPLICATE_INPUT("TDL-091", ERROR, true),
    DUPLICATE_CONFIG("TDL-092", ERROR, true),

    ACTOR_REFERENCES_IN_SCRIPTLET_VALUES("TDL-093", INFO),
    ACTOR_REFERENCES_IN_SCRIPTLET_REFS("TDL-093", INFO),
    ACTOR_REFERENCES_IN_SCRIPTLET_VALUES_AND_REFS("TDL-093", INFO),

    DUPLICATE_INTERNAL_SCRIPTLET_PROPERTY_NAME("TDL-094", ERROR),
    DUPLICATE_PROPERTY_NAME("TDL-095", ERROR, true),
    INTERNAL_SCRIPTLET_OUTPUT_NOT_FOUND_AS_VARIABLE("TDL-096", ERROR),
    EXTERNAL_SCRIPTLET_OUTPUT_NOT_FOUND_AS_VARIABLE("TDL-097", ERROR),
    DUPLICATE_INTERNAL_SCRIPTLET_DEFINITION_NAME("TDL-098", ERROR),
    DUPLICATE_DEFINITION_NAME("TDL-099", ERROR, true),
    NO_RESOURCE_FOUND("TDL-100", ERROR),

    DOUBLE_PROCESSING_OPERATION("TDL-101", WARNING, true),
    NAMED_AND_UNNAMED_HANDLER_INPUT("TDL-102", ERROR, true),
    UNEXPECTED_HANDLER_UNNAMED_INPUTS("TDL-103", ERROR, true),
    MISSING_HANDLER_UNNAMED_INPUTS("TDL-104", ERROR, true),
    DOUBLE_PROCESSING_INPUTS("TDL-105", WARNING, true),
    DOUBLE_CALL_INPUTS("TDL-106", WARNING, true),
    MULTIPLE_SUT_ACTORS_DEFINED_IN_TEST_CASE("TDL-107", ERROR, true),
    CONSTANT_REFERENCE_OUTSIDE_SCRIPTLET("TDL-108", ERROR, false),
    SCRIPTLET_CALLED_RECURSIVELY("TDL-109", ERROR, false),
    SCRIPTLET_ACTOR_REFERENCE_INVALID("TDL-110", ERROR, false),
    SCRIPTLET_ACTOR_REFERENCED_NOT_IN_TEST_CASE("TDL-111", ERROR, false),
    SCRIPTLET_ACTOR_REFERENCE_WITHOUT_INPUT("TDL-112", ERROR, false),
    SCRIPTLET_ACTOR_NOT_DEFINED_IN_TEST_CASE("TDL-113", ERROR, false),
    MISSING_TX_AND_HANDLER_STEP("TDL-114", ERROR, true),
    STEP_CONNECTION_PROPERTIES_IGNORED("TDL-115", WARNING, true),
    STEP_WITH_BOTH_TX_AND_HANDLER("TDL-116", WARNING, true),
    POTENTIALLY_INVALID_SCRIPTLET_CONTEXT_VARIABLE("TDL-117", INFO, false),
    MISSING_PROCESSING_OPERATION("TDL-118", WARNING, true),
    DUPLICATE_TEST_CASE_REFERENCE("TDL-119", ERROR),
    DEPRECATED_HANDLER("TDL-120", WARNING, true),
    DEPRECATED_HANDLER_WITH_REPLACEMENT("TDL-121", WARNING, true),
    SCRIPTLET_EMPTY_AND_DEFAULT_INPUTS("TDL-122", WARNING, false),
    NON_CONSECUTIVE_TEST_CASES_IN_GROUP("TDL-123", WARNING),
    TEST_CASE_GROUP_NOT_USED("TDL-124", WARNING),
    TEST_CASE_GROUP_WITH_SINGLE_TEST_CASE("TDL-125", WARNING),
    TEST_CASE_GROUP_WITH_TEST_CASES_FOR_DIFFERENT_SUTS("TDL-126", ERROR),
    MISSING_ACTOR_REFERENCE("TDL-127", ERROR, false),
    ACTOR_REFERENCES_IN_SCRIPTLET_MISSING("TDL-128", INFO),
    INTERACTION_WITH_INPUTS_IS_NON_BLOCKING("TDL-129", WARNING, true),
    INTERACTION_WITH_INPUTS_MIGHT_BE_NON_BLOCKING("TDL-129", WARNING, true),
    INTERACTION_WITH_NON_CUSTOM_HANDLER("TDL-130", ERROR, true),
    INTERACTION_WITH_UNEXPECTED_HANDLER_INPUTS("TDL-131", WARNING, true),
    INTERACTION_WITHOUT_EXPECTED_HANDLER("TDL-132", ERROR, true),
    INTERACTION_WITH_UNEXPECTED_HANDLER("TDL-133", WARNING, true),
    FOREACH_MISSING_ITERATOR_COLLECTION("TDL-134", WARNING, true),
    FOREACH_MISSING_ITERATION_END("TDL-135", ERROR, true),
    MISSING_ACTOR_REFERENCE_IN_TRANSACTION("TDL-136", ERROR, false),
    HANDLER_TIMEOUT_DEFINED_WHEN_USING_TRANSACTION("TDL-137", WARNING, true),
    POTENTIALLY_INVALID_ACTOR_VARIABLE("TDL-138", INFO),
    INVALID_MULTIPLE_ATTRIBUTE("TDL-139", WARNING, true),
    EXTERNAL_ACTOR_REFERENCES_NOT_CHECKED("TDL-140", INFO),
    EXTERNAL_PARAMETER_REFERENCES_NOT_CHECKED("TDL-141", INFO),
    INTERACTION_DEPENDENCY_INCOMPLETE("TDL-142", ERROR, true),
    INTERACTION_DEPENDENCY_INVALID_REFERENCE("TDL-143", ERROR, true),
    RESULT_NOT_SUPPORTED_ON_LISTEN("TDL-144", ERROR, true),
    ACTOR_ENDPOINT_DOCUMENTATION_BOTH_AS_VALUE_AND_IMPORT("TDL-145", WARNING),
    ACTOR_ENDPOINT_DOCUMENTATION_REFERENCE_INVALID("TDL-146", ERROR),

    RADIO_BUTTON_WITHOUT_OPTIONS("TDL-147", ERROR, true),
    INVALID_MULTIPLE_ATTRIBUTE_FOR_CHOICE("TDL-148", WARNING, true),
    PARAMETER_RADIO_BUTTON_WITHOUT_ALLOWED_VALUES("TDL-149", ERROR),

    TRANSLATION_BUNDLE_NOT_FOUND("TDL-150", ERROR, true),
    TRANSLATION_BUNDLE_INVALID("TDL-151", ERROR, true),
    TRANSLATION_BUNDLE_NAME_RESERVED("TDL-152", ERROR, true),
    TRANSLATION_BUNDLE_NAME_CLASH("TDL-153", ERROR, true),
    EXTERNAL_TRANSLATION_BUNDLE_USED("TDL-154", INFO),
    TRANSLATION_KEY_NOT_FOUND("TDL-155", WARNING, true),
    TRANSLATION_KEYS_MISSING_IN_LANGUAGE("TDL-156", WARNING, true),
    LOCALISED_DOCUMENTATION_WITHOUT_VARIANT("TDL-157", WARNING, true),
    INVALID_TRANSLATION_KEY("TDL-158", WARNING, true),
    LOCALISED_IMPORT_WITHOUT_VARIANT("TDL-159", WARNING, true)
    ;

    private static final String BUNDLE = "com.gitb.vs.tdl.tdl-messages";
    private static final ResourceBundle.Control CONTROL = ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES);

    private final String code;
    private final ErrorLevel level;
    private final boolean prefixWithResourceType;

    ErrorCode(String code, ErrorLevel level) {
        this(code, level, false);
    }

    ErrorCode(String code, ErrorLevel level, boolean prefixWithResourceType) {
        this.code = code;
        this.level = level;
        this.prefixWithResourceType = prefixWithResourceType;
    }

    public String getCode() {
        return code;
    }

    /**
     * Get the text of a message key of the validator's bundle in the provided language (English if no locale is
     * provided or if the language is not available). The base file is the English reference (no "_en" variant is
     * needed because fallback to the JVM's default locale is disabled).
     */
    public static String text(Locale locale, String key) {
        Locale localeToUse = (locale == null) ? Locale.ENGLISH : locale;
        try {
            return ResourceBundle.getBundle(BUNDLE, localeToUse, CONTROL).getString(key);
        } catch (MissingResourceException e) {
            if (!Locale.ENGLISH.equals(localeToUse)) {
                return text(Locale.ENGLISH, key);
            }
            return key;
        }
    }

    /**
     * Get the message for this error in the provided language, prefixed with the error's code.
     */
    public String getMessage(Locale locale, String... arguments) {
        Locale localeToUse = (locale == null) ? Locale.ENGLISH : locale;
        // Missing keys in a language fall back to the English text.
        String pattern = text(localeToUse, name());
        if (arguments == null || arguments.length == 0) {
            // Still run through MessageFormat so that quote escaping behaves the same with and without arguments.
            return "["+code+"] " + new MessageFormat(pattern, localeToUse).format(new Object[0]);
        }
        return "["+code+"] " + new MessageFormat(pattern, localeToUse).format(Arrays.copyOf(arguments, arguments.length, Object[].class));
    }

    public ErrorLevel getLevel() {
        return level;
    }

    public boolean isPrefixWithResourceType() {
        return prefixWithResourceType;
    }
}
