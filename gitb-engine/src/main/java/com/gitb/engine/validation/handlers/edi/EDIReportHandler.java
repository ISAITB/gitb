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

package com.gitb.engine.validation.handlers.edi;

import jakarta.xml.bind.JAXBElement;

import com.gitb.core.AnyContent;
import com.gitb.core.ValueEmbeddingEnumeration;
import com.gitb.tr.BAR;
import com.gitb.tr.TAR;
import com.gitb.tr.TestAssertionGroupReportsType;
import com.gitb.tr.TestAssertionReportType;
import com.gitb.tr.TestResultType;
import com.gitb.types.DataType;
import com.gitb.types.StringType;
import com.gitb.engine.utils.EngineTexts;
import com.gitb.engine.validation.handlers.common.AbstractReportHandler;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class EDIReportHandler extends AbstractReportHandler{

    private static final Logger logger = LoggerFactory.getLogger(EDIReportHandler.class);

	public static final String EDI_ITEM_NAME = "EDI";

    private final Locale locale;

    protected EDIReportHandler(StringType edi, Locale locale) {
        super();
        this.locale = locale == null ? Locale.ENGLISH : locale;

        AnyContent attachment = new AnyContent();
	    attachment.setType(DataType.MAP_DATA_TYPE);

	    AnyContent ediAttachment = new AnyContent();
	    ediAttachment.setName(EDI_ITEM_NAME);
	    ediAttachment.setEmbeddingMethod(ValueEmbeddingEnumeration.STRING);
	    ediAttachment.setType(DataType.STRING_DATA_TYPE);
	    ediAttachment.setValue(edi.getValue());
	    attachment.getItem().add(ediAttachment);
	    
	    report.setName(EngineTexts.text(this.locale, "report.edi.name"));
        report.setReports(new TestAssertionGroupReportsType());
	    report.setContext(attachment);
    }

    public TAR createReport() {
        //Report is filled by ErrorHandler methods
        return report;
    }

    public void addError(int result, String errorMessage) {
        report.setResult(TestResultType.FAILURE);
        BAR error = new BAR();
        error.setDescription(errorMessage);
        error.setLocation(EDI_ITEM_NAME+":"+(-result/100)+":"+(-result%100));
	    JAXBElement<TestAssertionReportType> element = objectFactory.createTestAssertionGroupReportsTypeError(error);
	    report.getReports().getInfoOrWarningOrError().add(element);
    }

    /**
     * Add an error for a segment that cannot be validated, listing one or more examples of correct usage.
     *
     * @param result The validation result (encoding the line and column).
     * @param segment The segment type (e.g. "UNH").
     * @param examples The examples of correct usage (at least one).
     */
    public void addSegmentError(int result, String segment, String... examples) {
        var description = new StringBuilder(EngineTexts.text(locale, "edi.segmentInvalid", segment, examples[0]));
        for (int i = 1; i < examples.length; i++) {
            description.append('\n').append(EngineTexts.text(locale, "edi.segmentExampleAlternative", examples[i]));
        }
        addError(result, description.toString());
    }

    /**
     * Add an error with a localised text.
     *
     * @param key The key of the text in the engine messages.
     * @param args The text's arguments.
     */
    public void addText(String key, Object... args) {
        addError(EngineTexts.text(locale, key, args));
    }

    public void addError(String errorMessage) {
        report.setResult(TestResultType.FAILURE);
        BAR error = new BAR();
        error.setDescription(errorMessage);
        JAXBElement<TestAssertionReportType> element = objectFactory.createTestAssertionGroupReportsTypeError(error);
        report.getReports().getInfoOrWarningOrError().add(element);
    }
}