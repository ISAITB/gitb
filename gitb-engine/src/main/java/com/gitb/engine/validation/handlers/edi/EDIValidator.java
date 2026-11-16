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

import com.gitb.core.Configuration;
import com.gitb.engine.utils.EngineTexts;
import com.gitb.engine.utils.HandlerUtils;
import com.gitb.engine.validation.ValidationHandler;
import com.gitb.engine.validation.handlers.common.AbstractValidator;
import com.gitb.tr.TestStepReportType;
import com.gitb.types.BinaryType;
import com.gitb.types.DataType;
import com.gitb.types.StringType;

import java.util.List;
import java.util.Map;

/**
 * Created by senan on 06/08/2015.
 */
@ValidationHandler(name="EDIValidator")
public class EDIValidator extends AbstractValidator {

    private static final String CONTENT_ARGUMENT_NAME = "edidocument";
    private static final String SEGMENT_TERMINATOR = "'";
    private static final String MODULE_DEFINITION_XML = "/validation/edi-validator-definition.xml";

    public EDIValidator() {
        this.validatorDefinition = readModuleDefinition(MODULE_DEFINITION_XML);
    }

    @Override
    public TestStepReportType validate(List<Configuration> configurations, Map<String, DataType> inputs) {
        //get inputs
        BinaryType content   = (BinaryType) inputs.get(CONTENT_ARGUMENT_NAME);
        String stringContent = new String(content.getValue());
        StringType document  = new StringType(stringContent);

        //create error handler
        var sessionInput = inputs.get(HandlerUtils.SESSION_INPUT);
        var reportHandler = new EDIReportHandler(document, EngineTexts.locale(sessionInput == null ? null : (String) sessionInput.getValue()));

        String[] parsedInvoice= stringContent.split("\\r?\\n");

        boolean una=false, unb=false, unz = false;

        for (String s : parsedInvoice) {
            // checking the first 3 characters of the line in order to
            // find segment type and use the appropriate function for that segment

            String segment = s;
            if (segment.lastIndexOf(SEGMENT_TERMINATOR) > 0) {
                segment = segment.substring(0, segment.lastIndexOf(SEGMENT_TERMINATOR));
            }
            String lead = segment.substring(0, 3);

            switch (lead) {
                case "UNA":
                    una = true;
                    break;

                case "UNB":
                    unb = true;
                    break;

                case "UNZ":
                    unz = true;
                    break;

                case "UNH":
                    validateUNH(segment, reportHandler);
                    break;

                case "BGM":
                    validateBGM(segment, reportHandler);
                    break;

                case "DTM":
                    validateDTM(segment, reportHandler);
                    break;

                case "PAI":
                    validatePAI(segment, reportHandler);
                    break;

                case "FTX":
                    validateFTX(segment, reportHandler);
                    break;

                case "NAD":
                    validateNAD(segment, reportHandler);
                    break;

                case "RFF":
                    validateRFF(segment, reportHandler);
                    break;

                case "CTA":
                    validateCTA(segment, reportHandler);
                    break;

                case "CUX":
                    validateCUX(segment, reportHandler);
                    break;

                case "PAT":
                    validatePAT(segment, reportHandler);
                    break;

                case "PCD":
                    validatePCD(segment, reportHandler);
                    break;

                case "MOA":
                    validateMOA(segment, reportHandler);
                    break;

                case "LIN":
                    validateLIN(segment, reportHandler);
                    break;

                case "PIA":
                    validatePIA(segment, reportHandler);
                    break;

                case "IMD":
                    validateIMD(segment, reportHandler);
                    break;

                case "QTY":
                    validateQTY(segment, reportHandler);
                    break;

                case "ALI":
                    validateALI(segment, reportHandler);
                    break;

                case "GIN":
                    validateGIN(segment, reportHandler);
                    break;

                case "PRI":
                    validatePRI(segment, reportHandler);
                    break;

                case "TAX":
                    validateTAX(segment, reportHandler);
                    break;

                case "LOC":
                    validateLOC(segment, reportHandler);
                    break;

                case "UNS":
                    validateUNS(segment, reportHandler);
                    break;

                case "UNT":
                    validateUNT(segment, reportHandler);
                    break;

                case "CNT":
                    validateCNT(segment, reportHandler);
                    break;

                default:
                    reportHandler.addText("edi.invalidSegmentType", lead);
                    break;
            }
        }

        if(!una ) {
            reportHandler.addText("edi.missingField", "UNA");
        }

        if(!unb) {
            reportHandler.addText("edi.missingField", "UNB");
        }

        if(!unz) {
            reportHandler.addText("edi.missingField", "UNZ");
        }

        return reportHandler.createReport();
    }

    private boolean validateUNH(String segment, EDIReportHandler reportHandler){
        int result= checkINV(segment,
                new int[][] {{-4},{-14},{-6,-3,-3,-2,6}},
                new String[][]{{"UNH ,UNH"},{""},{"INVOIC","D","96A","UN","A14051"}});

        if(result < 0) {
            reportHandler.addSegmentError(result, "UNH", "UNH +0001+INVOIC:D:96A:UN:A14051'");
            return false;
        }
        return true;
    }

    private boolean validateBGM(String line, EDIReportHandler reportHandler){
        int result= checkINV(line,
                new int[][] {{-3},{3,3,3,35},{35,3},{3}},
                new String[][]{{"BGM"},{"380,395"},{"",",7,9,"},{"AP"}});

        if(result < 0) {
            reportHandler.addSegmentError(result, "BGM", "BGM+380::+12345678:9+AP'");
            return false;
        }
        return true;
    }

    private boolean validateDTM(String line, EDIReportHandler reportHandler){
        int result= checkINV(line,
                new int[][] {{-3},{-3,35,3}},
                new String[][]{{"DTM"},{"137,131,171,134,140,50","","102"}});

        if(result < 0) {
            reportHandler.addSegmentError(result, "DTM", "DTM+137:19980610:102'");
            return false;
        }
        return true;
    }

    private boolean validatePAI(String line, EDIReportHandler reportHandler){
        int result= checkINV(line,
                new int[][] {{-3},{3,3,3,3,3,3}},
                new String[][]{{"PAI"},{"","",",1,20,21,31,55,","","","10"}});

        if(result < 0) {
            reportHandler.addSegmentError(result, "PAI", "PAI+::31::10'");
            return false;
        }
        return true;
    }

    private boolean validateFTX(String line, EDIReportHandler reportHandler){
        int result= checkINV(line,
                new int[][] {{-3},{-3,3},{3},{3,3,3},{-70,70,70,70,70,3}},
                new String[][]{{"FTX"},{"AAI,AAB,REG,ABL"}});

        if(result < 0) {
            reportHandler.addSegmentError(result, "FTX", "FTX+AAI+++On 01.04.99 change to EURO'", "FTX+CHG++31::10+Price deterioration in the rubber industry");
            return false;
        }
        return true;
    }

    private boolean validateNAD(String line, EDIReportHandler reportHandler){
        int result= checkINV(line,
                new int[][] {{-3},{-3},{-35,3,3},{-35,35,35,35,35},{-35,35,35,35,35,3},{35,35,35,35},
                        {35},{9},{9},{3}},
                new String[][]{{"NAD"},{"BY,CN,SU,SE"}, {"","","5,10,91,92"}, {},{},{},
                        {},{},{},{"DE,BE,ES,FR,GB,IT,NL,PT,US"}});

        if(result < 0) {
            reportHandler.addSegmentError(result, "NAD", "NAD+BY+22334455::91+Street:P.O. Box:Postcode:Place+König Buyer+++++DE'");
            return false;
        }
        return true;
    }

    private boolean validateRFF(String line, EDIReportHandler reportHandler){
        int result= checkINV(line,
                new int[][] {{-3},{-3,35,6,35}},
                new String[][]{{"RFF"},{"ADE,VA,FC,XA,AAK,ACD,ACW,AHL,ON,PP"}});

        if(result < 0) {
            reportHandler.addSegmentError(result, "RFF", "RFF+ADE:77477447'");
            return false;
        }
        return true;
    }

    private boolean validateCTA(String line, EDIReportHandler reportHandler){
        int result= checkINV(line,
                new int[][] {{-3},{3,17,35}},
                new String[][]{{"CTA"},{"AD,PD,IC,NT"}});

        if(result < 0) {
            reportHandler.addSegmentError(result, "CTA", "CTA+AD+:Heinz Tester'");
            return false;
        }
        return true;
    }

    private boolean validateCUX(String line, EDIReportHandler reportHandler){
        int result= checkINV(line,
                new int[][] {{-3},{-3,3,3,4},{3,3,3,4},{12,3}},
                new String[][]{{"CUX"},{"2","DEM,GBP,FRF,USD,EUR","3,4,11"},
                        {"3","DEM,GBP,FRF,USD,EUR","3,4,11"}});

        if(result < 0) {
            reportHandler.addSegmentError(result, "CUX", "CUX+2:EUR:4+3:GBP:3+1.44568'");
            return false;
        }
        return true;
    }

    private boolean validatePAT(String line, EDIReportHandler reportHandler){
        int result= checkINV(line,
                new int[][] {{-3},{-3},{17,3,3,35,35},{3,3,3,3}},
                new String[][]{{"PAT"},{",1,22,"}});

        if(result < 0) {
            reportHandler.addSegmentError(result, "PAT", "PAT+1'");
            return false;
        }
        return true;
    }

    private boolean validatePCD(String line, EDIReportHandler reportHandler){
        int result= checkINV(line,
                new int[][] {{-3},{3,10,3,3,3}},
                new String[][]{{"PCD"},{"7,12"}});

        if(result < 0) {
            reportHandler.addSegmentError(result, "PCD", "PCD+12:2.00'");
            return false;
        }
        return true;
    }

    private boolean validateMOA(String line, EDIReportHandler reportHandler){
        int result= checkINV(line,
                new int[][] {{-3},{3,18,3,3,3}},
                new String[][]{{"MOA"},{"124,125,77,79,109,176,8,52,203"}});

        if(result < 0) {
            reportHandler.addSegmentError(result, "MOA", "MOA+77:348.00:4'");
            return false;
        }
        return true;
    }

    private boolean validateLIN(String line, EDIReportHandler reportHandler){
        int result= checkINV(line,
                new int[][] {{-3},{6},{3},{35,3}},
                new String[][]{{"LIN"},{""},{""},{"","IN"}});

        if(result < 0) {
            reportHandler.addSegmentError(result, "LIN", "LIN+1++4711:IN'");
            return false;
        }
        return true;
    }

    private boolean validatePIA(String line, EDIReportHandler reportHandler){
        int result= checkINV(line,
                new int[][] {{-3},{-3},{35,3,3,3},{35,3,3,3},{35,3,3,3},{35,3,3,3},{35,3,3,3}},
                new String[][]{{"PIA"},{""},{"","SA","",""},{"","DR","",""},{"","EC","",""}});

        if(result < 0) {
            reportHandler.addSegmentError(result, "PIA", "PIA+1+5822:SA'");
            return false;
        }
        return true;
    }

    private boolean validateIMD(String line, EDIReportHandler reportHandler){
        int result= checkINV(line,
                new int[][] {{-3},{3},{3},{17,3,3,35,35}},
                new String[][]{{"IMD"},{""},{""},{"","","","",""}});

        if(result < 0) {
            reportHandler.addSegmentError(result, "IMD", "IMD+++:::Wing:'");
            return false;
        }
        return true;
    }

    private boolean validateQTY(String line, EDIReportHandler reportHandler){
        int result= checkINV(line,
                new int[][] {{-3},{-3,-15,3}},
                new String[][]{{"QTY"},{"12,20,47,48,61,119,121,124","","PCE,KGM,MTR,LTR,NPR"}});

        if(result < 0) {
            reportHandler.addSegmentError(result, "QTY", "QTY+12:15:PCE'");
            return false;
        }
        return true;
    }

    private boolean validateALI(String line, EDIReportHandler reportHandler){
        int result= checkINV(line,
                new int[][] {{-3},{3},{3},{3}},
                new String[][]{{"ALI"},{"BE,DE,ES,FR,GB,IT,NL,PT,US"},{""},{"69"}});

        if(result < 0) {
            reportHandler.addSegmentError(result, "ALI", "ALI+DE++'", "ALI+DE'");
            return false;
        }
        return true;
    }

    private boolean validateGIN(String line, EDIReportHandler reportHandler){
        int result= checkINV(line,
                new int[][] {{-3},{-3},{-35}},
                new String[][]{{"GIN"},{"BN"},{""}});

        if(result < 0) {
            reportHandler.addSegmentError(result, "GIN", "GIN+BN+87654321'");
            return false;
        }
        return true;
    }

    private boolean validatePRI(String line, EDIReportHandler reportHandler){
        int result= checkINV(line,
                new int[][] {{-3},{-3,15,3,3,9,3}},
                new String[][]{{"PRI"},{"AAA","","","CON,AAK,AAL,CP","","PCE,KGM,MTR,LTR,NPR"}});

        if(result < 0) {
            reportHandler.addSegmentError(result, "PRI", "PRI+AAA:1980::CON:100:PCE'");
            return false;
        }
        return true;
    }

    private boolean validateTAX(String line, EDIReportHandler reportHandler){
        int result= checkINV(line,
                new int[][] {{-3},{-3},{3},{6},{15},{7,3,3,17},{3}},
                new String[][]{{"TAX"},{"7"},{"VAT"}});

        if(result < 0) {
            reportHandler.addSegmentError(result, "TAX", "TAX+7+VAT+++:::16.00+'", "TAX+7+VAT:::+++:::16.00:+'");
            return false;
        }
        return true;
    }

    private boolean validateLOC(String line, EDIReportHandler reportHandler){
        int result= checkINV(line,
                new int[][] {{-3},{-3},{25,3,3,70}},
                new String[][]{{"LOC"},{"11"}});

        if(result < 0) {
            reportHandler.addSegmentError(result, "LOC", "LOC+11+Gate ABC123:::second gate back glass door left'");
            return false;
        }
        return true;
    }

    private boolean validateUNS(String line, EDIReportHandler reportHandler){
        int result= checkINV(line,
                new int[][] {{-3},{-1}},
                new String[][]{{"UNS"},{"S"}});

        if(result < 0) {
            reportHandler.addSegmentError(result, "UNS", "UNS+S'");
            return false;
        }
        return true;
    }

    private boolean validateUNT(String line, EDIReportHandler reportHandler){
        int result= checkINV(line,
                new int[][] {{-3},{-6},{-14}},
                new String[][]{{"UNT"}});

        if(result < 0) {
            reportHandler.addSegmentError(result, "UNT", "UNT+147+0001'");
            return false;
        }
        return true;
    }

    private boolean validateCNT(String line, EDIReportHandler reportHandler){
        int result= checkINV(line,
                new int[][] {{-3},{-3},{-18}},
                new String[][]{{"CNT"}});

        if(result < 0) {
            reportHandler.addSegmentError(result, "CNT", "CNT+31:1'");
            return false;
        }
        return true;
    }

    /**
     * A function for checking if the line is satisfying the references
     * for checking the length of conditional types just send the length for that field as a parameter
     * for checking the length of mandatory fields add a "-" before sending the length as a parameter
     *
     * @param line the invoice line
     * @param flens lengths of fields
     * @param mstr mandatory strings
     */
    protected int checkINV(String line, int[][] flens, String[][] mstr) {
        String[] t1= line.split("\\+");
        int flen;
        for(int i=0;i<flens.length && i<t1.length ;i++) {

            String[] t2= t1[i].split(":");

            for(int j=0;j<flens[i].length;j++) {
                 //check Valid Values for fields
                flen= flens[i][j];

                 //if negative, it is mandatory
                if(flen<0 && t2[j].isEmpty()) {
                    //mandatory field is null: error
                    return -100*i-j;
                }
                if(j>=t2.length) continue;

                //Conditional fields not given
                if(t2[j].isEmpty()) continue;

                //Conditional field, NULL value
                if(flen<0) flen= -flen;

                if(flen<t2[j].length()) {
                    //longer than field max length
                    return -100*i-j;
                }
                if(i>=mstr.length || j>= mstr[i].length || mstr[i][j].isEmpty())
                    continue;

                if(!(mstr[i][j] + ",").contains(t2[j] + ",")) {
                    return -100*i-j;
                }
            }
        }
        //no errors
        return 0;
    }
}
