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

import {CodeEditorModalComponent} from '../../code-editor-modal/code-editor-modal.component';
import {AssertionReport} from '../assertion-report';
import {Indicator} from '../../code-editor-modal/indicator';
import {ReportService} from 'src/app/services/report.service';
import {AnyContent} from '../any-content';
import {map as rxMap, mergeMap, Observable, of, share} from 'rxjs';
import {HtmlService} from 'src/app/services/html.service';
import {DataService} from 'src/app/services/data.service';
import {FileReference} from 'src/app/types/file-reference';
import {ValueType} from 'src/app/types/value-type';
import {ValueWithMetadata} from 'src/app/types/value-with-metadata';
import {BaseComponent} from 'src/app/pages/base-component.component';
import {NgbModal} from '@ng-bootstrap/ng-bootstrap';
import {formatterTypeFor} from '../../code-editor/code-formatter';
import {normalizeMimeType} from '../../code-editor/code-editor-language';

export abstract class ReportSupport extends BaseComponent {

  constructor(
    private readonly modalService: NgbModal,
    private readonly reportService: ReportService,
    private readonly htmlService: HtmlService,
    protected readonly dataService: DataService
  ) {
    super();
  }

  private loadedDataUrlReferences: { [key: string]: FileReference } = {};
  private loadedArrayBufferReferences: { [key: string]: FileReference } = {};

  commonOpen(content: AnyContent, sessionId: string, assertionReports?: AssertionReport[], lineNumber?: number) {
    let valueObservable: Observable<ValueWithMetadata>;
    if (this.isFileReference(content)) {
      valueObservable = this.downloadFileReference(sessionId, content, true).pipe(
        mergeMap((data) => {
          if (data.dataAsDataURL) {
            return of({value: data.dataAsDataURL, valueType: ValueType.dataURL, mimeType: data.mimeType});
          } else { // Should normally never happen.
            return of({value: new TextDecoder('utf-8').decode(data.dataAsBytes), valueType: ValueType.string, mimeType: data.mimeType});
          }
        })
      );
    } else {
      let valueToShow = content.valueToUse!;
      let valueType = ValueType.string;
      let mimeType = undefined;
      if (content.embeddingMethod == 'BASE64') {
        if (this.dataService.isDataURL(valueToShow)) {
          mimeType = this.dataService.mimeTypeFromDataURL(valueToShow);
          valueType = ValueType.dataURL;
        } else {
          valueType = ValueType.base64;
        }
      } else if (content.embeddingMethod == 'STRING') {
        if (this.dataService.isImageType(content.mimeType)) {
          mimeType = content.mimeType;
          if (this.dataService.isDataURL(valueToShow)) {
            valueType = ValueType.dataURL;
          } else {
            if (this.dataService.isMarkup(valueToShow)) {
              valueToShow = this.dataService.stringToBase64(valueToShow);
            }
            valueType = ValueType.base64;
          }
        }
      }
      valueObservable = of({value: valueToShow, valueType: valueType, mimeType: mimeType});
    }
    return valueObservable.pipe(
      rxMap((valueInfo) => {
        if (content.mimeType != undefined) {
          valueInfo.mimeType = content.mimeType;
        }
        this.openEditorWindow(
          content.name == undefined ? '' : content.name,
          valueInfo,
          assertionReports,
          lineNumber
        );
      }),
      share()
    );
  }

  private openEditorWindow(name: string, value: ValueWithMetadata, assertionReports?: AssertionReport[], lineNumber?: number) {
    if (value != undefined && value.value != undefined && value.valueType != ValueType.string && value.mimeType != undefined && this.dataService.isImageType(value.mimeType)) {
      let valueToUse = value.value; // Keep as-is if data URL
      if (value.valueType == ValueType.base64) {
        valueToUse = this.dataService.dataUrlFromBase64(value.value, value.mimeType);
      }
      const title = name ? name : this.i18n.t('diagram.content.imagePreview');
      this.htmlService.showHtml(
        title,
        '<div class=\'report-image-container\'><img src=\'' + valueToUse + '\'></div>',
        'modal-lg',
        undefined,
        () => this.openImageInNewTab(valueToUse, title)
      );
    } else {
      let valueToUse = value?.value; // Keep as-is if string
      if (value != undefined) {
        if (value.valueType == ValueType.base64) {
          valueToUse = this.dataService.base64ToString(value.value);
        } else if (value.valueType == ValueType.dataURL) {
          valueToUse = this.dataService.base64ToString(this.dataService.base64FromDataURL(value.value));
        }
      } else {
        valueToUse = '';
      }
      const indicators = this.extractRelatedIndicators(name, assertionReports);
      const modal = this.modalService.open(CodeEditorModalComponent, { modalDialogClass: 'modal-lg' })
      const modalInstance = modal.componentInstance as CodeEditorModalComponent
      modalInstance.documentName = name
      modalInstance.indicators = indicators
      modalInstance.lineNumber = lineNumber
      let mimeTypeToUse = value.mimeType
      const declaredMimeType = normalizeMimeType(mimeTypeToUse)
      if (declaredMimeType == undefined || declaredMimeType == 'text/plain' || declaredMimeType == 'application/octet-stream') {
        // Best guess from the content if no specific type was declared.
        mimeTypeToUse = this.dataService.refineTextMimeType(valueToUse) ?? mimeTypeToUse
      }
      // Pretty-printing is only offered if the type was declared or guessed (not for the highlighting fallback).
      const prettyPrint = mimeTypeToUse != undefined && formatterTypeFor(mimeTypeToUse) != undefined
      if (mimeTypeToUse == undefined) {
        mimeTypeToUse = 'application/xml'
      }
      modalInstance.editorOptions = {
        value: valueToUse,
        readOnly: true,
        lineNumbers: true,
        mode: mimeTypeToUse,
        prettyPrint: prettyPrint
      }
    }
  }

  private openImageInNewTab(imageUrl: string, title: string) {
    // The image is wrapped in a page of ours: browsers block navigation to data URLs, and an SVG opened as a
    // document could run scripts with the application's origin (scripts never run for SVGs shown in an img).
    const tab = window.open('', '_blank');
    if (tab) {
      tab.opener = null;
      tab.document.title = title;
      tab.document.body.style.margin = '0';
      const image = tab.document.createElement('img');
      image.src = imageUrl;
      image.alt = title;
      image.style.display = 'block';
      tab.document.body.appendChild(image);
    }
  }

  private extractRelatedIndicators(name?: string, assertionReports?: AssertionReport[]) {
    if (name == undefined || assertionReports == undefined) {
      return [];
    }
    let relatedAssertionReports = assertionReports.filter((assertionReport) => {
      let location = assertionReport.extractedLocation;
      return name != undefined && location != undefined && location.name.toLowerCase() == name.toLowerCase();
    });
    let indicators: Indicator[] = relatedAssertionReports.map((assertionReport) => {
      let location = assertionReport.extractedLocation;
      const indicator: Indicator = {
        location: location!,
        type: assertionReport.type,
        description: assertionReport.value.description
      };
      return indicator;
    });
    return indicators;
  }

  isFileReference(item: AnyContent) {
    return item?.valueToUse != undefined && item.valueToUse.startsWith('___[[') && item.valueToUse.endsWith(']]___');
  }

  getFileReference(item: AnyContent): string {
    return item.valueToUse!.slice(5, item.valueToUse!.length - 5);
  }

  downloadFileReference(sessionId: string, anyContent: AnyContent, asDataURL: boolean): Observable<FileReference> {
    const dataId = this.getFileReference(anyContent);
    if (asDataURL) {
      if (this.loadedDataUrlReferences[dataId] == undefined) {
        return this.reportService.getTestStepReportDataAsDataUrl(sessionId, dataId, anyContent.mimeType).pipe(
          mergeMap((response) => {
            this.loadedDataUrlReferences[dataId] = response;
            return of(response);
          })
        );
      } else {
        return of(this.loadedDataUrlReferences[dataId]);
      }
    } else {
      if (this.loadedArrayBufferReferences[dataId] == undefined) {
        return this.reportService.getTestStepReportData(sessionId, dataId, anyContent.mimeType).pipe(
          mergeMap((response) => {
            let mimeType: string | undefined;
            if (response.headers.has('Content-Type')) {
              mimeType = response.headers.get('Content-Type') as string;
            }
            const result: FileReference = {
              dataAsBytes: response.body as ArrayBuffer,
              mimeType: mimeType
            };
            this.loadedArrayBufferReferences[dataId] = result;
            return of(result);
          })
        );
      } else {
        return of(this.loadedArrayBufferReferences[dataId]);
      }
    }
  }

}
