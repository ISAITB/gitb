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

package com.gitb.engine.validation.handlers.xsd;

import com.gitb.XmlSchemaVersion;
import com.gitb.core.Configuration;
import com.gitb.engine.utils.EngineTexts;
import com.gitb.engine.utils.HandlerUtils;
import com.gitb.engine.validation.ValidationHandler;
import com.gitb.engine.validation.handlers.common.AbstractValidator;
import com.gitb.engine.validation.handlers.common.XmlInputProvider;
import com.gitb.exceptions.GITBEngineInternalError;
import com.gitb.tr.TestStepReportType;
import com.gitb.types.*;
import com.gitb.utils.XMLUtils;
import org.w3c.dom.Node;
import org.xml.sax.SAXException;

import javax.xml.stream.XMLStreamException;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamSource;
import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Created by senan on 9/16/14.
 */
@ValidationHandler(name="XsdValidator")
public class XsdValidator extends AbstractValidator {

    public static final String XML_ARGUMENT_NAME = "xml";
    public static final String XSD_ARGUMENT_NAME = "xsd";
    public static final String SHOW_SCHEMA_ARGUMENT_NAME  = "showSchema";
    public static final String SORT_BY_SEVERITY_ARGUMENT_NAME  = "sortBySeverity";
    public static final String SCHEMA_VERSION_ARGUMENT_NAME  = "schemaVersion";
    private static final String MODULE_DEFINITION_XML = "/validation/xsd-validator-definition.xml";

    public XsdValidator() {
        this.validatorDefinition = readModuleDefinition(MODULE_DEFINITION_XML);
    }

    @Override
    public TestStepReportType validate(List<Configuration> configurations, Map<String, DataType> inputs) {
        ObjectType contentToProcess = getAndConvert(inputs, XML_ARGUMENT_NAME, DataType.OBJECT_DATA_TYPE, ObjectType.class);
        return validate(configurations, inputs, new XmlInputProvider(contentToProcess));
    }

    /**
     * Carry out the validation using an {@link XmlInputProvider} supplied by the caller, rather than building one
     * from scratch. Used by {@code XmlValidator} to share a single serialisation of the input content across the
     * XSD and every Schematron validation of one {@code verify} step.
     *
     * @param configurations The step configuration.
     * @param inputs The step inputs.
     * @param inputProvider The shared input provider.
     * @return The validation report.
     */
    public TestStepReportType validate(List<Configuration> configurations, Map<String, DataType> inputs, XmlInputProvider inputProvider) {
        // Get inputs.
        SchemaType xsd = getAndConvert(inputs, XSD_ARGUMENT_NAME, DataType.SCHEMA_DATA_TYPE, SchemaType.class);
        BooleanType showSchema = getAndConvert(inputs, SHOW_SCHEMA_ARGUMENT_NAME, DataType.BOOLEAN_DATA_TYPE, BooleanType.class);
        BooleanType sortBySeverity = getAndConvert(inputs, SORT_BY_SEVERITY_ARGUMENT_NAME, DataType.BOOLEAN_DATA_TYPE, BooleanType.class);
        Optional<XmlSchemaVersion> schemaVersion = Optional.ofNullable(getAndConvert(inputs, SCHEMA_VERSION_ARGUMENT_NAME, DataType.STRING_DATA_TYPE, StringType.class))
                .map(v -> XmlSchemaVersion.from(v.getValue()));
        var sessionInput = inputs.get(HandlerUtils.SESSION_INPUT);
        String sessionId = sessionInput == null ? null : (String) sessionInput.getValue();
        // Create error handler.
        XsdReportHandler handler = new XsdReportHandler(inputProvider.getContentAsString(), (showSchema == null || showSchema.getValue())?xsd:null);
        // Validate.
        try {
            var schemaSource = new DOMSource((Node)xsd.getValue());
            XMLUtils.validateAgainstSchema(
                    // Use a StreamSource rather than a DomSource below to be able to get the line & column number of possible errors.
                    new StreamSource(new ByteArrayInputStream(inputProvider.getSerialisedContent())),
                    schemaSource,
                    handler,
                    new XSDResolver(xsd.getImportTestSuite(), getTestCaseId(inputs), xsd.getImportPath()),
                    schemaVersion.orElseGet(() -> XMLUtils.parseSchemaVersion(schemaSource)),
                    EngineTexts.locale(sessionId)
            );
        } catch (XMLStreamException | SAXException e) {
            // This case would only come up if the content cannot be parsed.
            throw new GITBEngineInternalError("Unable to read input as XML document.", e);
        }
        var report = handler.createReport();
        report.setName(EngineTexts.text(EngineTexts.locale(sessionId), "report.xsd.name"));
        if (sortBySeverity != null && sortBySeverity.getValue()) {
            sortReport(report, false);
        }
        return report;
    }
}
