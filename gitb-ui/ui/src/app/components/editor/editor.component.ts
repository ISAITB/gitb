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

import {Component, EventEmitter, forwardRef, Input, NgZone, OnInit, ViewChild, ChangeDetectionStrategy, inject} from '@angular/core';
import { I18nService } from 'src/app/services/i18n.service';
import { ControlValueAccessor, NG_VALUE_ACCESSOR } from '@angular/forms';
import { DataService } from 'src/app/services/data.service';
import { HUGERTE_LANGUAGES } from 'src/app/common/languages';
import { EditorComponent as HugeRteEditorComponent } from '@hugerte/hugerte-angular';

@Component({
    selector: 'app-editor',
    template: '<editor #editor [init]="editorConfig" [(ngModel)]="editorValue" [ngModelOptions]="{standalone: true}"></editor>',
    providers: [
        {
            provide: NG_VALUE_ACCESSOR,
            useExisting: forwardRef(() => EditorComponent),
            multi: true
        }
    ],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class EditorComponent implements OnInit, ControlValueAccessor {

  @Input() type:'normal'|'minimal'|'pdf'|'line' = 'normal'
  @Input() height?: number
  @Input() focusOnInit = false
  @Input() newHeight?: EventEmitter<number>
  private resizeObserver?: ResizeObserver
  @ViewChild("editor") editor?: HugeRteEditorComponent;
  private static readonly MIN_CONTENT_HEIGHT = 70
  editorConfig: any = {}
  private readonly i18n = inject(I18nService)
  _editorValue: string = ''
  onChange = (_: any) => {}
  onTouched = () => {}

  constructor(private readonly dataService: DataService, private readonly zone: NgZone) {}

  set editorValue(value: string) {
    this._editorValue = value
    this.emitChanges()
  }

  get editorValue() {
    return this._editorValue
  }

  ngOnInit(): void {
    let heightToUse: number
    if (this.height == undefined) {
      if (this.type == 'line') {
        heightToUse = 150
      } else {
        heightToUse = 300
      }
    } else {
      heightToUse = this.height
    }
    let config:any = {
      height: heightToUse,
      min_height: 70,
      menubar: false,
      branding: false,
      base_url: this.dataService.completePath('/assets/build/hugerte', true),
      cache_suffix: this.dataService.configuration.versionNumber,
      content_css: 'assets/build/styles.css,api/theme/css',
      body_class: 'editor-body',
      suffix: '.min',
      convert_unsafe_embeds: true,
      link_default_target: '_blank',
      link_target_list: [
        { text: this.i18n.t('editor.newWindow'), value: '_blank' },
        { text: this.i18n.t('editor.currentWindow'), value: '' }
      ],
      // The editor body renders inside its own iframe, so a click/focus inside it never reaches the
      // outer document - any open dropdown/options panel elsewhere on the page (which closes itself on
      // a document:click it never receives) would otherwise stay open. Reuse the app's existing
      // "something else just claimed attention" signal instead of a new mechanism - MultiSelectFilterComponent
      // and CheckboxOptionPanelComponent already close themselves on it.
      setup: (editor: any) => {
        editor.on('click focus', () => this.zone.run(() => this.dataService.signalButtonPopup(this)))
        // Likewise, a keydown inside the iframe never reaches the window of a modal containing the editor, so
        // Escape would do nothing while the focus is in the editor body. Forward it to the editor container (in
        // the outer document), so that the modal handles it as it does for any other field (e.g. through its
        // beforeDismiss cancel operation). Not done in fullscreen mode, where Escape is used to leave it.
        editor.on('keydown', (event: KeyboardEvent) => {
          if (event.key === 'Escape' && !event.defaultPrevented) {
            const container: HTMLElement|undefined = editor.getContainer?.()
            const fullscreen = editor.plugins?.fullscreen?.isFullscreen?.()
            if (container && !fullscreen && container.closest('.modal')) {
              container.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', code: 'Escape', bubbles: true, cancelable: true }))
            }
          }
        })
        if (this.focusOnInit) {
          editor.on('init', () => editor.focus())
        }
        // The minimum height applies to the editing area, not to the whole editor (including toolbar and status bar).
        editor.on('init ResizeWindow ResizeEditor', () => this.updateMinHeight(editor))
        // The size of the editor's own controls is only known once the editor is displayed (it may be initialised in a
        // collapsed section) and changes with its layout, so it is determined whenever the editor's size changes.
        editor.on('init', () => {
          const container = editor.getContainer()
          if (container && typeof ResizeObserver != 'undefined') {
            this.resizeObserver = new ResizeObserver(() => this.updateMinHeight(editor))
            this.resizeObserver.observe(container)
          }
        })
        editor.on('remove', () => this.resizeObserver?.disconnect())
      }
    }
    const editorLanguage = HUGERTE_LANGUAGES[this.i18n.language]
    if (editorLanguage) {
      // The editor's own texts (toolbar, dialogs) in the language of the application.
      config.language = editorLanguage
      config.language_url = `${config.base_url}/langs/${editorLanguage}.js`
    }
    if (this.type == 'normal') {
      config.plugins = 'advlist autolink lists link image charmap preview anchor searchreplace visualblocks code fullscreen insertdatetime media table code'
      config.toolbar = 'undo redo | code | insert | styles | bold italic | charmap | forecolor backcolor | fontsize | alignleft aligncenter alignright alignjustify | bullist numlist outdent indent | link image | table tabledelete | tableprops tablerowprops tablecellprops | tableinsertrowbefore tableinsertrowafter tabledeleterow | tableinsertcolbefore tableinsertcolafter tabledeletecol'
      config.table_appearance_options = true
    } else if (this.type == 'minimal') {
      config.plugins = 'advlist autolink lists link charmap preview anchor searchreplace visualblocks code fullscreen insertdatetime media table code'
      config.toolbar = 'bold italic | charmap | bullist numlist outdent indent | link'
    } else if (this.type == 'pdf') {
      // Same as normal
      config.plugins = 'advlist autolink lists link image charmap preview anchor searchreplace visualblocks code fullscreen insertdatetime media table code'
      config.toolbar = 'undo redo | code | insert | styles | bold italic | charmap | forecolor backcolor | fontsize | alignleft aligncenter alignright alignjustify | bullist numlist outdent indent | link image | table tabledelete | tableprops tablerowprops tablecellprops | tableinsertrowbefore tableinsertrowafter tabledeleterow | tableinsertcolbefore tableinsertcolafter tabledeletecol'
      config.table_appearance_options = true
    } else if (this.type == 'line') {
      config.plugins =  'autolink link charmap anchor visualblocks code fullscreen code'
      config.toolbar = 'bold italic | charmap | link'
    }
    this.editorConfig = config
    if (this.newHeight) {
      this.newHeight.subscribe(value => {
        if (this.editor?.editor.editorContainer) {
          this.editor.editor.editorContainer.style.height = value+"px"
        }
      })
    }
  }

  /**
   * Make the minimum height of the editor such that its editing area is never smaller than MIN_CONTENT_HEIGHT (the
   * toolbar can wrap, so the space for the editor's own controls is determined from the current layout).
   */
  private updateMinHeight(editor: any) {
    const container = editor.getContainer?.()
    const area = editor.getContentAreaContainer?.()
    // Nothing can be determined while the editor is not displayed (e.g. in a collapsed section).
    if (container && area && container.offsetHeight > 0 && area.offsetHeight > 0) {
      const chrome = container.offsetHeight - area.offsetHeight
      if (chrome >= 0) {
        editor.options.set('min_height', chrome + EditorComponent.MIN_CONTENT_HEIGHT)
        // Also correct an editor that is already smaller (e.g. the toolbar wrapped after a resize of the window).
        if (area.offsetHeight < EditorComponent.MIN_CONTENT_HEIGHT) {
          container.style.height = (chrome + EditorComponent.MIN_CONTENT_HEIGHT) + 'px'
        }
      }
    }
  }

  emitChanges() {
    this.onChange(this._editorValue)
    this.onTouched()
  }

  writeValue(value: string): void {
    this._editorValue = value
  }

  registerOnChange(fn: any): void {
    this.onChange = fn
  }

  registerOnTouched(fn: any): void {
    this.onTouched = fn
  }

}
