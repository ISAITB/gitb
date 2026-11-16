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

import { Component, ElementRef, EventEmitter, HostListener, Input, OnDestroy, OnInit, Output, ViewChild, ChangeDetectionStrategy, inject } from '@angular/core';
import { I18nService } from 'src/app/services/i18n.service';
import { ReplaySubject, Subscription } from 'rxjs';
import { Constants } from 'src/app/common/constants';
import { DataService } from 'src/app/services/data.service';
import { DragSupportService } from 'src/app/services/drag-support.service';
import { PopupService } from 'src/app/services/popup.service';
import { FileData } from 'src/app/types/file-data.type';
import { InvalidFormControlConfig } from 'src/app/types/invalid-form-control-config';

@Component({
    selector: 'app-file-select',
    templateUrl: './file-select.component.html',
    styleUrls: ['./file-select.component.less'],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class FileSelectComponent implements OnInit, OnDestroy {

  @Input() icon?: string
  @Input() fileName?: string
  @Input() placeholder = 'Drop or browse for file ...'
  @Input() accepts?: string[]
  @Input() maxSize!: number
  @Input() extraActions = false
  @Input() disableUpload = false
  @Input() reset?: EventEmitter<void>
  private _validation?: ReplaySubject<InvalidFormControlConfig>
  // The validation subject can change over the component's lifetime (e.g. when a list of inputs is re-indexed).
  @Input() set validation(validation: ReplaySubject<InvalidFormControlConfig>|undefined) {
    this._validation = validation
    this.validationStateSubscription?.unsubscribe()
    this.validationStateSubscription = undefined
    this.hasValidation = false
    if (validation) {
      this.validationStateSubscription = validation.subscribe((status) => {
        this.hasValidation = status.invalid == true && status.feedback != undefined
      })
    }
  }
  get validation(): ReplaySubject<InvalidFormControlConfig>|undefined {
    return this._validation
  }
  @Output() onUpload: EventEmitter<FileData> = new EventEmitter()
  @ViewChild('fileInput') fileInput?: ElementRef

  Constants = Constants
  private readonly i18n = inject(I18nService)

  maxSizeKbs?: number
  acceptString?: string
  dragActive = false
  dropActive = false
  validationStateSubscription?: Subscription
  hasValidation = false

  constructor(
    private readonly dataService: DataService,
    private readonly dragSupport: DragSupportService,
    private readonly popupService: PopupService
  ) { }

  ngOnInit(): void {
    if (this.accepts != undefined && this.accepts.length > 0) {
      this.acceptString = this.accepts.join(',')
    }
    if (this.maxSize == undefined) {
      this.maxSizeKbs = this.dataService.configuration.savedFileMaxSize
      this.maxSize = Number(this.dataService.configuration.savedFileMaxSize) * 1024
    }
    if (this.reset) {
      this.reset.subscribe(() => {
        if (this.fileInput) {
          this.fileInput.nativeElement.value = null
        }
      })
    }
    this.dragSupport.onDragStartChange$.subscribe(() => {
      if (!this.disableUpload) {
        this.dragActive = true
      }
    })
    this.dragSupport.onDragLeaveChange$.subscribe(() => {
      if (!this.disableUpload) {
        this.dragActive = false
      }
    })
    this.dragSupport.onDragDropChange$.subscribe(() => {
      if (!this.disableUpload) {
        this.dragActive = false
      }
    })
  }

  ngOnDestroy(): void {
    if (this.validationStateSubscription) {
      this.validationStateSubscription.unsubscribe()
    }
  }

  onFileChange() {
    const files: { [key: string]: File} = this.fileInput?.nativeElement.files
    this.selectFile(files[0])
  }

  private selectFile(file: File) {
    if (file != undefined && file.size > 0) {
      if (this.maxSize > 0 && file.size >= this.maxSize) {
        this.popupService.warning(this.i18n.t('common.fileSelect.maxSize', {size: this.maxSizeKbs}))
        if (this.fileInput) {
          this.fileInput.nativeElement.value = null
        }
      } else {
        this.onUpload.emit({
          name: file.name,
          size: file.size,
          type: file.type,
          file: file,
          uuid: crypto.randomUUID()
        })
      }
    }
  }

  onButtonClick(): void {
    if (!this.disableUpload) {
      this.fileInput!.nativeElement.click()
    }
  }

  @HostListener('dragover', ['$event'])
  onDragOver(event: DragEvent) {
    if (!this.disableUpload) {
      event.preventDefault()
      this.dropActive = true
    }
  }

  @HostListener('dragleave', ['$event'])
  onDragLeave(event: DragEvent) {
    if (!this.disableUpload) {
      event.preventDefault()
      this.dropActive = false
    }
  }

  @HostListener('drop', ['$event'])
  onDrop(event: DragEvent) {
    if (!this.disableUpload) {
      event.preventDefault()
      event.stopPropagation()
      this.dropActive = false
      this.dragSupport.dragDrop()
      if (event.dataTransfer && event.dataTransfer.files) {
        if (event.dataTransfer.files.length > 0) {
          if (event.dataTransfer.files.length == 1) {
            const file = event.dataTransfer.files.item(0)
            if (file) {
              this.selectFile(file)
            }
          } else {
            this.popupService.warning(this.i18n.t('common.fileSelect.singleFileOnly'))
          }
        }
      }
    }
  }

}
