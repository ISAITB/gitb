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

import {Component, Input, OnInit, ChangeDetectionStrategy} from '@angular/core';
import {DataService} from 'src/app/services/data.service';
import {CommunityService} from 'src/app/services/community.service';
import {LanguageService} from 'src/app/services/language.service';
import {CustomProperty} from 'src/app/types/custom-property.type';
import {Constants} from '../../common/constants';
import {NgbActiveModal} from '@ng-bootstrap/ng-bootstrap';
import {Observable} from 'rxjs';

@Component({
    selector: 'app-preview-parameters-modal',
    templateUrl: './preview-parameters-modal.component.html',
    styles: [],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class PreviewParametersModalComponent implements OnInit {

  @Input() parameters!: CustomProperty[]
  @Input() parameterType!: 'organisation'|'system'
  @Input() modalTitle!: string
  @Input() hasRegistrationCase!: boolean
  @Input() propertiesRequiredInRegistration = false
  /** The documentation as recorded (in the default language). */
  @Input() documentation?: string
  /** The translations of the documentation (by language). */
  @Input() documentationTranslations: Record<string, string> = {}
  @Input() communityId!: number
  /** The codes of the languages the texts of the properties can be previewed in (none if there is no choice). */
  @Input() languages: string[] = []
  /** The code of the language selected initially. */
  @Input() language?: string
  mode = 'user'
  parametersForRegistration: CustomProperty[] = []
  previewLanguage!: string
  languagePending = false
  documentationToShow?: string
  private recordedParameters!: CustomProperty[]

  constructor(
    public readonly dataService: DataService,
    private readonly modalRef: NgbActiveModal,
    private readonly communityService: CommunityService,
    private readonly languageService: LanguageService
  ) { }

  ngOnInit(): void {
    this.recordedParameters = this.parameters
    this.documentationToShow = this.documentation
		if (!this.dataService.configuration.registrationEnabled) {
			this.hasRegistrationCase = false
    }
    this.updateParametersForRegistration()
    this.previewLanguage = this.language ?? this.languageService.defaultLanguage
    if (this.previewLanguage != this.languageService.defaultLanguage) {
      this.languageChanged(this.previewLanguage)
    }
  }

  private updateParametersForRegistration() {
    this.parametersForRegistration = []
    if (this.hasRegistrationCase) {
      for (let param of this.parameters) {
        if (param.inSelfRegistration) {
          this.parametersForRegistration.push(param)
        }
      }
    }
  }

  /**
   * The names, descriptions, allowed values and documentation of the properties are shown in the selected language. The
   * texts that are part of the form itself remain in the language of the application.
   */
  languageChanged(language: string) {
    this.previewLanguage = language
    if (language == this.languageService.defaultLanguage) {
      this.languagePending = false
      this.parameters = this.recordedParameters
      this.documentationToShow = this.documentation
      this.updateParametersForRegistration()
    } else {
      this.languagePending = true
      let loader: Observable<CustomProperty[]>
      if (this.parameterType == 'organisation') {
        loader = this.communityService.getOrganisationParameters(this.communityId, undefined, undefined, undefined, language)
      } else {
        loader = this.communityService.getSystemParameters(this.communityId, undefined, undefined, undefined, language)
      }
      loader.subscribe((data) => {
        if (this.previewLanguage == language) {
          this.parameters = data
          this.documentationToShow = this.documentationTranslations[language] ?? this.documentation
          this.updateParametersForRegistration()
        }
      }).add(() => {
        if (this.previewLanguage == language) {
          this.languagePending = false
        }
      })
    }
  }

	hasVisibleProperties() {
		let properties = this.parameters
		if (this.mode == 'registration') {
			properties = this.parametersForRegistration
    }
		let result = false
		if (properties?.length > 0) {
			if (this.mode == 'admin') {
				result = true
      } else {
				for (const prop of properties) {
					if (!prop.hidden) {
						result = true
          }
        }
      }
    }
		return result
  }

	close() {
    this.modalRef.dismiss()
  }

  protected readonly Constants = Constants;
}
