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

import {Injectable} from '@angular/core';
import {mergeMap, Observable, of, Subscriber, throwError} from 'rxjs';
import {ErrorDataArrayBuffer} from '../types/error-data-array-buffer.type';
import {ErrorData} from '../types/error-data.type';
import {ConfirmationDialogService} from './confirmation-dialog.service';
import {Constants} from '../common/constants';
import {ErrorComponent} from '../modals/error/error.component';
import {BaseRestService} from './base-rest.service';
import {ROUTES} from '../common/global';
import {HttpErrorResponse} from '@angular/common/http';
import {Organisation} from '../types/organisation.type';
import {CustomContent} from '../types/custom-content';
import {ErrorDescription} from '../types/error-description';
import {DataService} from './data.service';
import {I18nService} from './i18n.service';
import {CodeEditorModalComponent} from '../components/code-editor-modal/code-editor-modal.component';
import {Alert} from '../types/alert.type';
import {NgbModal} from '@ng-bootstrap/ng-bootstrap';

@Injectable({
  providedIn: 'root'
})
export class ErrorService {

  private errorCurrentlyDisplayed = false

  constructor(
    private readonly confirmationDialogService: ConfirmationDialogService,
    private readonly modalService: NgbModal,
    private readonly baseRestService: BaseRestService,
    private readonly dataService: DataService,
    private readonly i18n: I18nService
  ) { }

  customErrorHandler(title: string|undefined, message: string, error: string|ErrorData|ErrorDataArrayBuffer): Observable<any> {
    this.showSimpleErrorMessage(title, message)
    return throwError(() => error)
  }

  showSimpleErrorMessage(title: string|undefined, message: string) {
    let error: ErrorData = {
      statusText: title,
      error: { error_description: message }
    }
    this.showErrorMessage(error)
  }

  private isErrorDataArrayBuffer(error: string|ErrorData|ErrorDataArrayBuffer): error is ErrorDataArrayBuffer {
    return (error as ErrorDataArrayBuffer).data !== undefined && (error as ErrorDataArrayBuffer).data instanceof ArrayBuffer
  }

  showErrorMessage(error: string|ErrorData|ErrorDataArrayBuffer): void {
    this.showErrorMessageInternal(error).subscribe(() => {})
  }

  private fromHttpErrorResponse(error: HttpErrorResponse) {
    let message = this.i18n.t('error.internalServiceCall')
    if (error.error?.error?.message != undefined) {
      message = this.i18n.t('error.internalServiceCallDetails', {message: error.error.error.message})
    }
    return message
  }

  private showErrorMessageInternal(error: undefined|string|ErrorData|ErrorDataArrayBuffer|HttpErrorResponse): Observable<boolean> {
    return new Observable<boolean>((observer) => {
      if (this.errorCurrentlyDisplayed) {
        observer.next(true)
        observer.complete()
      } else {
        let errorObj:ErrorData
        if (!error) {
          errorObj = {}
        } else {
          if (typeof error == 'string' || error instanceof String) {
            errorObj = {
              error: {
                error_description: <string>error
              }
            }
          } else if (error instanceof HttpErrorResponse) {
            let errorInfoToUse: ErrorDescription = {}
            try {
              if (error.error != undefined) {
                if (error.error instanceof ArrayBuffer) {
                  const decoder = new TextDecoder("utf-8")
                  const decoded = JSON.parse(decoder.decode(error.error)) as ErrorDescription|undefined
                  if (decoded?.error_description != undefined) {
                    errorInfoToUse = decoded
                  }
                } else if (typeof error.error == 'string' || error.error instanceof String) {
                  errorInfoToUse = JSON.parse(error.error as string)
                } else {
                  errorInfoToUse = error.error
                }
              }
            } catch (e) {
              if (error.status > 0) {
                errorInfoToUse.error_description = this.i18n.t('error.unexpectedWithStatus', {status: error.status})
              } else {
                errorInfoToUse.error_description = this.i18n.t('error.unexpected')
              }
            }
            errorObj = {
              error: {
                error_code: errorInfoToUse.error_code,
                error_description: errorInfoToUse.error_description,
                error_key: errorInfoToUse.error_key,
                error_params: errorInfoToUse.error_params,
                error_id: errorInfoToUse.error_id
              }
            }
            if (errorObj.error?.error_description == undefined) {
              errorObj.error!.error_description = this.fromHttpErrorResponse(error)
            }
          } else if (this.isErrorDataArrayBuffer(error)) {
            errorObj = {
              error: {
                error_description: this.i18n.t('error.binaryData')
              }
            }
          } else {
            errorObj = error as ErrorData
          }
        }
        if (errorObj.error && errorObj.error.error_id) {
          // An error ID is assigned only to unexpected errors
          if (errorObj.template == undefined) {
            this.getVendorProfile().subscribe((vendor) => {
              if (vendor.errorTemplates) {
                errorObj.template = vendor.errorTemplates.content
                this.openModal(errorObj, observer)
              } else {
                let communityId = vendor.community
                this.getCommunityDefaultErrorTemplate(communityId).subscribe((data) => {
                  if (data.exists == true) {
                    errorObj.template = data.content
                  }
                  this.openModal(errorObj, observer)
                })
              }
            })
          } else {
            this.openModal(errorObj, observer)
          }
        } else {
          // Expected errors (e.g. validation errors) that have clear error messages
          this.openModal(errorObj, observer)
        }
      }
    })
  }

  private getCommunityDefaultErrorTemplate(communityId: number) {
    return this.baseRestService.get<CustomContent>({
      path: ROUTES.controllers.CustomContentService.getCommunityDefaultCustomContent().url,
      authenticate: true,
      params: {
        type: Constants.CUSTOM_CONTENT_TYPE.ERROR_TEMPLATE,
        community_id: communityId
      }
    })
  }

  private getVendorProfile(): Observable<any> {
    return this.baseRestService.get<Organisation>({
      path: ROUTES.controllers.AccountService.getVendorProfile().url,
      authenticate: true
    })
  }

  private openModal(error: ErrorData, observer: Subscriber<boolean>) {
    console.error('Error caught: ' + JSON.stringify(error))
    if (!this.errorCurrentlyDisplayed) {
      this.errorCurrentlyDisplayed = true
      if (!error.template || error.template == '') {
        if (error.error && error.error.error_id) {
          error.template =
            '<p>'+Constants.PLACEHOLDER__ERROR_DESCRIPTION+'</p>' +
            '<span><b>'+this.i18n.t('error.reference')+' </b>'+Constants.PLACEHOLDER__ERROR_ID+'</span>'
        } else {
          error.template = '<span>'+Constants.PLACEHOLDER__ERROR_DESCRIPTION+'</span>'
        }
      }
      const modal = this.modalService.open(ErrorComponent)
      const modalInstance = modal.componentInstance as ErrorComponent
      modalInstance.error = error
      modal.hidden.subscribe(() => {
        observer.next(true)
        observer.complete()
        this.errorCurrentlyDisplayed = false
      })
    }
  }

  popupErrorsArray(errorArray: string[]|undefined, title?: string, contentType?: string, alert?: Alert) {
    let content = this.dataService.errorArrayToString(errorArray)
    if (contentType == undefined) {
      contentType = 'text/plain'
    } else if (contentType == 'application/json') {
      content = this.dataService.prettifyJSON(content)
    }
    let titleToUse = title
    if (titleToUse == undefined) {
      titleToUse = this.i18n.t('error.messages')
    }
    const modal = this.modalService.open(CodeEditorModalComponent, { size: 'lg' })
    const modalInstance = modal.componentInstance as CodeEditorModalComponent
    modalInstance.alert = alert
    modalInstance.documentName = titleToUse
    modalInstance.editorOptions = {
      value: content,
      readOnly: true,
      copy: true,
      lineNumbers: false,
      styleClass: 'editor-short',
      mode: contentType
    }
  }

  /**
   * The text of a notification that may be needed before (or without) the UI texts being loaded, e.g. when the session
   * is found to be invalid while the application starts: if the texts are not available, built-in English is used.
   */
  private textOrBuiltIn(key: string, builtIn: string): string {
    return this.i18n.has(key) ? this.i18n.t(key) : builtIn
  }

  showInvalidSessionNotification(): Observable<boolean> {
    if (!this.errorCurrentlyDisplayed) {
      this.errorCurrentlyDisplayed = true
      return this.confirmationDialogService.notified(
        this.textOrBuiltIn('error.invalidSessionTitle', 'Invalid session'), // i18n-ignore
        this.textOrBuiltIn('error.invalidSessionMessage', 'Your current session is invalid. You will now return to the login screen to reconnect.'), // i18n-ignore
        this.textOrBuiltIn('common.button.close', 'Close'), // i18n-ignore
        Constants.BUTTON_ICON.CANCEL).pipe(
        mergeMap(() => {
          this.errorCurrentlyDisplayed = false
          return of(true)
        })
      )
    } else {
      return of(false)
    }
  }

  showUnauthorisedAccessError(): Observable<boolean> {
    if (!this.errorCurrentlyDisplayed) {
      this.errorCurrentlyDisplayed = true
      return this.confirmationDialogService.notified(
        this.textOrBuiltIn('error.accessForbiddenTitle', 'Access forbidden'), // i18n-ignore
        this.textOrBuiltIn('error.accessForbiddenMessage', 'You don\'t have access to view this information. Close this popup to return to the home page.'), // i18n-ignore
        this.textOrBuiltIn('common.button.close', 'Close'), // i18n-ignore
        Constants.BUTTON_ICON.CANCEL).pipe(
        mergeMap(() => {
          this.errorCurrentlyDisplayed = false
          return of(true)
        })
      )
    } else {
      return of(false)
    }
  }

}
