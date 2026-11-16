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
import {ROUTES} from '../common/global';
import {ErrorDescription} from '../types/error-description';
import {FileData} from '../types/file-data.type';
import {
  TranslationFileType,
  TranslationLanguageOverview,
  TranslationReportRow,
  TranslationValidationResult
} from '../types/translation-override';
import {RestService} from './rest.service';

@Injectable({
  providedIn: 'root'
})
export class TranslationOverrideService {

  constructor(private readonly restService: RestService) { }

  getOverview() {
    return this.restService.get<TranslationLanguageOverview[]>({
      path: ROUTES.controllers.TranslationOverrideService.getOverview().url,
      authenticate: true
    })
  }

  getReport(language: string) {
    return this.restService.get<TranslationReportRow[]>({
      path: ROUTES.controllers.TranslationOverrideService.getReport(language).url,
      authenticate: true
    })
  }

  downloadFile(language: string, type: TranslationFileType) {
    return this.restService.get<ArrayBuffer>({
      path: ROUTES.controllers.TranslationOverrideService.downloadFile(language).url,
      params: { type: type },
      authenticate: true,
      arrayBuffer: true
    })
  }

  downloadArchive(type: TranslationFileType) {
    return this.restService.get<ArrayBuffer>({
      path: ROUTES.controllers.TranslationOverrideService.downloadArchive().url,
      params: { type: type },
      authenticate: true,
      arrayBuffer: true
    })
  }

  /**
   * The name of a language in the language itself and in the default and available languages (language to name), as far
   * as they can be determined from the code.
   */
  suggestLanguageName(language: string) {
    return this.restService.get<{endonym?: string|null, names: Record<string, string>}>({
      path: ROUTES.controllers.TranslationOverrideService.suggestLanguageName(language).url,
      authenticate: true
    })
  }

  /**
   * Check an uploaded translations file (dry run) or save it as the override of the language. A new language is
   * added by providing its name in the language itself.
   */
  saveOverride(language: string, file: FileData, dryRun: boolean, newLanguageName?: string, newLanguageNames?: Record<string, string>) {
    return this.restService.post<TranslationValidationResult|ErrorDescription>({
      path: ROUTES.controllers.TranslationOverrideService.saveOverride(language).url,
      authenticate: true,
      data: {
        dryRun: dryRun,
        create: newLanguageName != undefined,
        endonym: newLanguageName,
        names: newLanguageNames == undefined ? undefined : JSON.stringify(newLanguageNames)
      },
      files: [{
        param: "file",
        data: file.file!
      }]
    })
  }

  /**
   * Replace the names of a language added by an administrator (language to name, including the language itself). The
   * resulting status of the language is returned.
   */
  saveNames(language: string, names: Record<string, string>) {
    return this.restService.post<TranslationLanguageOverview|ErrorDescription>({
      path: ROUTES.controllers.TranslationOverrideService.saveNames(language).url,
      authenticate: true,
      data: {
        names: JSON.stringify(names)
      }
    })
  }

  deleteOverride(language: string) {
    // The resulting status of the language is returned, unless it no longer exists.
    return this.restService.delete<TranslationLanguageOverview|undefined>({
      path: ROUTES.controllers.TranslationOverrideService.deleteOverride(language).url,
      authenticate: true
    })
  }

}
