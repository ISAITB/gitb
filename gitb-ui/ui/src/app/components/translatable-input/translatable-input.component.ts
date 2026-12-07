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

import {
  AfterViewInit,
  ChangeDetectionStrategy,
  ChangeDetectorRef,
  Component,
  ElementRef,
  EventEmitter,
  inject,
  Input,
  OnChanges,
  OnDestroy,
  Output,
  SimpleChanges,
  ViewChild
} from '@angular/core';
import {ReplaySubject} from 'rxjs';
import {Constants} from 'src/app/common/constants';
import {languageNameIn} from 'src/app/common/languages';
import {DataService} from 'src/app/services/data.service';
import {I18nService} from 'src/app/services/i18n.service';
import {InvalidFormControlConfig} from 'src/app/types/invalid-form-control-config';

interface LanguagePill {
  code: string
  /** The name of the language (for the tooltip). */
  name: string
  isDefault: boolean
  hasValue: boolean
}

/**
 * A text control (a line of text, several lines or rich text) whose text can also be provided in the other languages
 * available to users. The control shows a button to open a panel with a pill per language: the default language first
 * and then the other available languages (green if a text was provided). Selecting a language shows its text in the
 * same control. The text in the default language is the value of the control (the text that is stored with the entity),
 * whereas the texts in other languages are provided as a map of language to text. While the panel is hidden the control
 * always shows the text in the default language.
 */
@Component({
  selector: 'app-translatable-input',
  templateUrl: './translatable-input.component.html',
  styleUrls: ['./translatable-input.component.less'],
  changeDetection: ChangeDetectionStrategy.Eager,
  standalone: false,
  // The id is that of the inner control (so that labels and focus requests reach it): do not keep it on the host too.
  host: {'[attr.id]': 'null'}
})
export class TranslatableInputComponent implements OnChanges, AfterViewInit, OnDestroy {

  @Input() type: 'text'|'textarea'|'rich' = 'text'
  /** The type of editor if the control is for rich text. */
  @Input() editorType: 'normal'|'minimal'|'pdf'|'line' = 'minimal'
  /** The height of the editor if the control is for rich text. */
  @Input() editorHeight?: number
  @Input() id?: string
  @Input() name?: string
  @Input() maxlength?: number
  @Input() placeholder = ''
  /** Whether the line of text (type 'text') can be edited. */
  @Input() readonly = false
  @Input() rows = 4
  @Input() invalid?: ReplaySubject<InvalidFormControlConfig>
  /** The languages (e.g. the language of the text itself) that are not offered. */
  @Input() exclude: string[] = []
  /**
   * Whether translations can be provided even if data translations are not supported (e.g. for the names of languages,
   * which are configuration rather than data).
   */
  @Input() alwaysEnabled = false

  /** The text in the default language. */
  @Input() value: string|undefined = ''
  @Output() valueChange = new EventEmitter<string>()
  /** The texts in other languages. */
  @Input() translations: Record<string, string> = {}
  @Output() translationsChange = new EventEmitter<Record<string, string>>()

  @ViewChild('textInput') textInput?: ElementRef<HTMLInputElement>
  @ViewChild('scroller') scroller?: ElementRef<HTMLElement>
  @ViewChild('collapse') collapsePanel?: ElementRef<HTMLElement>
  @ViewChild('textarea') textarea?: ElementRef<HTMLTextAreaElement>

  protected readonly Constants = Constants
  private readonly dataService = inject(DataService)
  protected readonly i18n = inject(I18nService)
  private readonly changeDetector = inject(ChangeDetectorRef)

  open = false
  activeLanguage = ''
  pills: LanguagePill[] = []
  canScrollBack = false
  canScrollForward = false
  private resizeObserver?: ResizeObserver

  /** Place the focus on the line of text or the text area (nothing is focused for the rich text editor). */
  focus() {
    const element = this.textInput?.nativeElement ?? this.textarea?.nativeElement
    element?.focus()
  }

  get defaultLanguage(): string {
    return this.dataService.configuration?.defaultLanguage ?? 'en'
  }

  get hasTranslations(): boolean {
    return Object.values(this.translations ?? {}).some(text => text != undefined && text.trim().length > 0)
  }

  get defaultPill(): LanguagePill|undefined {
    return this.pills.find(pill => pill.isDefault)
  }

  get otherPills(): LanguagePill[] {
    return this.pills.filter(pill => !pill.isDefault)
  }

  /** The text shown in the control: the one of the language selected. */
  get text(): string {
    return this.activeLanguage == this.defaultLanguage ? (this.value ?? '') : (this.translations?.[this.activeLanguage] ?? '')
  }

  set text(text: string) {
    if (this.activeLanguage == this.defaultLanguage) {
      if (text != this.value) {
        this.value = text
        this.valueChange.emit(text)
      }
    } else if (text != (this.translations?.[this.activeLanguage] ?? '')) {
      this.translations = { ...(this.translations ?? {}), [this.activeLanguage]: text }
      this.translationsChange.emit(this.translations)
    }
    this.refreshPills()
  }

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['exclude'] || changes['value'] || changes['translations'] || this.pills.length == 0) {
      this.refreshPills()
    }
  }

  ngAfterViewInit(): void {
    this.observeSize()
  }

  ngOnDestroy(): void {
    this.resizeObserver?.disconnect()
  }

  private observeSize() {
    if (typeof ResizeObserver != 'undefined' && this.scroller) {
      this.resizeObserver?.disconnect()
      this.resizeObserver = new ResizeObserver(() => this.updateScrollState())
      this.resizeObserver.observe(this.scroller.nativeElement)
    }
  }

  private refreshPills() {
    const defaultLanguage = this.defaultLanguage
    const current = this.i18n.language
    const available = (this.dataService.configuration?.availableLanguages ?? []).filter(code => code != defaultLanguage && !this.exclude.includes(code))
    const codes = [defaultLanguage, ...available]
    if (!codes.includes(this.activeLanguage)) {
      this.activeLanguage = defaultLanguage
    }
    this.pills = codes.map(code => ({
      code: code,
      name: languageNameIn(code, current),
      isDefault: code == defaultLanguage,
      hasValue: (code == defaultLanguage ? (this.value ?? '') : (this.translations?.[code] ?? '')).trim().length > 0
    }))
  }

  /**
   * Whether a language is enabled for the community (always true for users other than community administrators). This is
   * evaluated whenever displayed, as the languages of the community can change while the control is presented.
   */
  isEnabled(code: string): boolean {
    const communityLanguages = this.communityLanguages
    return communityLanguages == undefined || communityLanguages.includes(code)
  }

  /**
   * The languages enabled for the community (the Test Bed default and the additional ones) when the user is a community
   * administrator, who works with the languages of their community. Test Bed administrators and (the unlikely case of)
   * other users see all languages as enabled, in which case this is undefined.
   */
  private get communityLanguages(): string[]|undefined {
    if (this.dataService.isCommunityAdmin && this.dataService.community != undefined) {
      return [this.defaultLanguage, ...(this.dataService.community.languages ?? [])]
    }
    return undefined
  }

  /** Whether there is a language to provide texts for, other than the default one. */
  get canTranslate(): boolean {
    return this.otherPills.length > 0 && (this.alwaysEnabled || this.dataService.dataTranslationsSupported)
  }

  /** Whether to hint (while the panel is hidden) that translations are missing. */
  get showBadge(): boolean {
    return !this.open && this.dataService.highlightMissingTranslations && this.otherPills.some(pill => this.isEnabled(pill.code) && !pill.hasValue)
  }

  toggle() {
    if (!this.open) {
      this.refreshPills()
      // Know whether the pills need scrolling before the panel starts to expand, so that the chevrons are part of it from
      // the start (rather than added once the animation completes, which would also change the height of the row).
      this.measureScrollNeed()
    } else {
      // With the panel hidden nothing indicates the language, so the control always shows the text in the default one.
      this.select(this.defaultLanguage)
    }
    this.open = !this.open
  }

  /**
   * Determine, while the panel is still collapsed, whether the pills need scrolling (i.e. do not fit without the
   * chevrons). The panel is laid out invisibly for the measurement, within a single frame.
   */
  private measureScrollNeed() {
    const scroller = this.scroller?.nativeElement
    const panel = this.collapsePanel?.nativeElement
    if (scroller && panel) {
      const display = panel.style.display
      const visibility = panel.style.visibility
      panel.style.display = 'block'
      panel.style.visibility = 'hidden'
      const back = scroller.scrollLeft > 0
      const forward = scroller.scrollLeft + scroller.clientWidth < scroller.scrollWidth - 1
      panel.style.display = display
      panel.style.visibility = visibility
      this.canScrollBack = back
      this.canScrollForward = forward
    }
  }

  /** The panel was shown: the size available to the pills is known. */
  panelShown() {
    this.observeSize()
    this.updateScrollState()
  }

  select(code: string) {
    if (code != this.activeLanguage) {
      this.activeLanguage = code
    }
  }

  scrollBy(direction: -1|1) {
    const element = this.scroller?.nativeElement
    if (element) {
      element.scrollBy({ left: direction * Math.max(element.clientWidth * 0.8, 40), behavior: 'smooth' })
    }
  }

  updateScrollState() {
    const element = this.scroller?.nativeElement
    const back = element != undefined && element.scrollLeft > 0
    const forward = element != undefined && element.scrollLeft + element.clientWidth < element.scrollWidth - 1
    if (back != this.canScrollBack || forward != this.canScrollForward) {
      this.canScrollBack = back
      this.canScrollForward = forward
      this.changeDetector.detectChanges()
    }
  }

}
