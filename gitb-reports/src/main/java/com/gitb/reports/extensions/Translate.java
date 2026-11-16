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
import freemarker.template.TemplateModelException;
import freemarker.template.utility.DeepUnwrap;
import org.apache.commons.text.StringEscapeUtils;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;

/**
 * The "t" function of the report templates: <code>${t('report.common.overview')}</code> or, with parameters given as
 * name and value pairs, <code>${t('report.some.key', 'name', value, 'other', otherValue)}</code>. The text is
 * HTML-escaped so that it can be included as is in the report's HTML.
 */
public class Translate implements TemplateMethodModelEx {

    private final BiFunction<String, Map<String, Object>, String> translator;
    private final boolean escape;

    public Translate(BiFunction<String, Map<String, Object>, String> translator) {
        this(translator, true);
    }

    /**
     * @param escape Whether the text is HTML-escaped. Use false (the "tRaw" function) for texts that are passed as
     *               arguments to macros that escape them themselves.
     */
    public Translate(BiFunction<String, Map<String, Object>, String> translator, boolean escape) {
        this.translator = translator;
        this.escape = escape;
    }

    /**
     * Translate the key (without escaping the result).
     */
    public static String translate(BiFunction<String, Map<String, Object>, String> translator, String key, Map<String, Object> params) {
        if (translator == null) {
            return key;
        }
        return translator.apply(key, params);
    }

    @Override
    public Object exec(List arguments) throws TemplateModelException {
        if (arguments == null || arguments.isEmpty()) {
            return null;
        }
        var key = String.valueOf(DeepUnwrap.unwrap((freemarker.template.TemplateModel) arguments.get(0)));
        Map<String, Object> params = new HashMap<>();
        for (int i = 1; i + 1 < arguments.size(); i += 2) {
            var name = String.valueOf(DeepUnwrap.unwrap((freemarker.template.TemplateModel) arguments.get(i)));
            params.put(name, DeepUnwrap.unwrap((freemarker.template.TemplateModel) arguments.get(i + 1)));
        }
        var text = translate(translator, key, params);
        return escape ? StringEscapeUtils.escapeHtml4(text) : text;
    }

}
