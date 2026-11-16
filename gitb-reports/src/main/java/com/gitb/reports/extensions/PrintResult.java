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

package com.gitb.reports.extensions;

import freemarker.template.TemplateMethodModelEx;

import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;

/**
 * Prints the text for a test result (SUCCESS, FAILURE, UNDEFINED) in the language of the report. The CSS class used for
 * the result is always based on the original value.
 */
public class PrintResult implements TemplateMethodModelEx {

    private final BiFunction<String, Map<String, Object>, String> translator;

    public PrintResult(BiFunction<String, Map<String, Object>, String> translator) {
        this.translator = translator;
    }

    @Override
    public Object exec(List arguments) {
        if (arguments != null && !arguments.isEmpty()) {
            var text = String.valueOf(arguments.get(0));
            return switch (text) {
                case "SUCCESS" -> Translate.translate(translator, "report.result.success", Map.of());
                case "FAILURE" -> Translate.translate(translator, "report.result.failure", Map.of());
                case "UNDEFINED" -> Translate.translate(translator, "report.result.incomplete", Map.of());
                default -> text;
            };
        }
        return null;
    }

}
