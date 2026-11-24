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
import {RestService} from './rest.service';
import {ROUTES} from '../common/global';
import {DataTranslations} from '../types/data-translations';
import {SystemConfiguration} from '../types/system-configuration';
import {ErrorDescription} from '../types/error-description';
import {Theme} from '../types/theme';
import {FileParam} from '../types/file-param.type';
import {HttpResponse} from '@angular/common/http';
import {EmailSettings} from '../types/email-settings';
import {ConfigurationValue} from '../types/configuration-value';
import {StartupWizardOptions} from '../types/startup-wizard-options';
import {SearchResult} from '../types/search-result';
import {RestApiEndpointDescription} from '../types/rest-api-endpoint-description';

@Injectable({
  providedIn: 'root'
})
export class SystemConfigurationService {

  constructor(private readonly restService: RestService) { }

  getConfigurationValues() {
    return this.restService.get<SystemConfiguration[]>({
      path: ROUTES.controllers.SystemConfigurationService.getConfigurationValues().url,
      authenticate: false
    })
  }

  getWelcomeTranslations() {
    return this.restService.get<DataTranslations>({
      path: ROUTES.controllers.SystemConfigurationService.getWelcomeTranslations().url,
      authenticate: true
    })
  }

  updateConfigurationValues(values: ConfigurationValue[], translations?: DataTranslations) {
    // Keyed by configuration name (rather than an array) so the backend's input sanitizer can treat
    // individual configuration values differently (e.g. skip the blacklist check for rich-text values
    // that are separately sanitised, such as the welcome page message).
    const configs: {[key: string]: string|null} = {}
    values.forEach(value => configs[value.name] = value.value ?? null)
    return this.restService.post<SystemConfiguration[]|undefined>({
      path: ROUTES.controllers.SystemConfigurationService.updateConfigurationValues().url,
      data: {
        values: JSON.stringify(configs),
        translations: translations ? JSON.stringify(translations) : undefined
      },
      authenticate: true
    })
  }

  updateConfigurationValue(name: string, value?: string) {
    const data: any = {
      name: name
    }
    if (value !== undefined) {
      data.parameter = value
    }
    return this.restService.post<SystemConfiguration|undefined>({
      path: ROUTES.controllers.SystemConfigurationService.updateConfigurationValue().url,
      data: data,
      authenticate: true
    })
  }

  getThemes(page: number|undefined, limit: number|undefined) {
    return this.restService.get<SearchResult<Theme>>({
      path: ROUTES.controllers.SystemConfigurationService.getThemes().url,
      authenticate: true,
      params: {
        page: page,
        limit: limit
      }
    })
  }

  getTheme(themeId: number) {
    return this.restService.get<Theme>({
      path: ROUTES.controllers.SystemConfigurationService.getTheme(themeId).url,
      authenticate: true
    })
  }

  previewThemeResource(themeId: number|undefined, resourcePath: string) {
    return this.restService.get<HttpResponse<ArrayBuffer>>({
      path: ROUTES.controllers.SystemConfigurationService.previewThemeResource().url,
      authenticate: true,
      arrayBuffer: true,
      params: {
        id: themeId,
        name: resourcePath
      },
      httpResponse: true
    })
  }

  deleteTheme(themeId: number) {
    return this.restService.delete<void>({
      path: ROUTES.controllers.SystemConfigurationService.deleteTheme(themeId).url,
      authenticate: true
    })
  }

  private prepareThemeData(theme: Theme): { data: any, files: FileParam[]|undefined } {
    const data = {
      key: theme.key,
      description: theme.description,
      active: theme.active,
      separatorTitleColor: theme.separatorTitleColor,
      modalTitleColor: theme.modalTitleColor,
      tableTitleColor: theme.tableTitleColor,
      cardTitleColor: theme.cardTitleColor,
      pageTitleColor: theme.pageTitleColor,
      headingColor: theme.headingColor,
      tabLinkColor: theme.tabLinkColor,
      footerTextColor: theme.footerTextColor,
      headerBackgroundColor: theme.headerBackgroundColor,
      headerBorderColor: theme.headerBorderColor,
      headerSeparatorColor: theme.headerSeparatorColor,
      footerBackgroundColor: theme.footerBackgroundColor,
      footerBorderColor: theme.footerBorderColor,
      footerLogoDisplay: theme.footerLogoDisplay,
      headerLogoPath: theme.headerLogoPath,
      footerLogoPath: theme.footerLogoPath,
      faviconPath: theme.faviconPath,
      primaryButtonColor: theme.primaryButtonColor,
      primaryButtonLabelColor: theme.primaryButtonLabelColor,
      primaryButtonHoverColor: theme.primaryButtonHoverColor,
      primaryButtonActiveColor: theme.primaryButtonActiveColor,
      secondaryButtonColor: theme.secondaryButtonColor,
      secondaryButtonLabelColor: theme.secondaryButtonLabelColor,
      secondaryButtonHoverColor: theme.secondaryButtonHoverColor,
      secondaryButtonActiveColor: theme.secondaryButtonActiveColor,
      welcomeLoginColor: theme.welcomeLoginColor,
      welcomeLoginLabelColor: theme.welcomeLoginLabelColor,
      welcomeOptionLabelColor: theme.welcomeOptionLabelColor,
      alertInfoBackgroundColor: theme.alertInfoBackgroundColor,
      alertInfoTextColor: theme.alertInfoTextColor,
      alertInfoBorderColor: theme.alertInfoBorderColor
    }
    let files: FileParam[]|undefined
    if (theme.headerLogoFile?.file || theme.footerLogoFile?.file || theme.faviconFile?.file) {
      files = []
      if (theme.headerLogoFile?.file) {
        files.push({ param: "headerLogoFile", data: theme.headerLogoFile.file })
      }
      if (theme.footerLogoFile?.file) {
        files.push({ param: "footerLogoFile", data: theme.footerLogoFile.file })
      }
      if (theme.faviconFile?.file) {
        files.push({ param: "faviconFile", data: theme.faviconFile.file })
      }
    }
    return { data: data, files: files }
  }

  activateTheme(themeId: number) {
    return this.restService.post<void>({
      path: ROUTES.controllers.SystemConfigurationService.activateTheme(themeId).url,
      authenticate: true
    })
  }

  updateTheme(theme: Theme) {
    const themeData = this.prepareThemeData(theme)
    return this.restService.post<ErrorDescription|void>({
      path: ROUTES.controllers.SystemConfigurationService.updateTheme(theme.id).url,
      authenticate: true,
      data: themeData.data,
      files: themeData.files
    })
  }

  createTheme(theme: Theme, referenceThemeId: number) {
    const themeData = this.prepareThemeData(theme)
    themeData.data.reference = referenceThemeId
    return this.restService.post<ErrorDescription|void>({
      path: ROUTES.controllers.SystemConfigurationService.createTheme().url,
      authenticate: true,
      data: themeData.data,
      files: themeData.files
    })
  }

  testEmailSettings(settings: EmailSettings, to: string) {
    const data = {
      settings: JSON.stringify(settings),
      to: to
    }
    return this.restService.post<{ success: boolean, messages?: string[] }>({
      path: ROUTES.controllers.SystemConfigurationService.testEmailSettings().url,
      authenticate: true,
      data: data
    })
  }

  completeStartupWizard(options: StartupWizardOptions) {
    const data: any = {
      samples: options.importSamples === true,
      api: options.enableRestApi === true,
      updates: options.enableSoftwareChecks === true
    }
    if (options.defaultLanguage != undefined && options.availableLanguages != undefined) {
      data.default_language = options.defaultLanguage
      data.available_languages = options.availableLanguages.join(',')
    }
    return this.restService.post<void>({
      path: ROUTES.controllers.SystemConfigurationService.completeStartupWizard().url,
      authenticate: true,
      data: data
    })
  }

  prepareForShutdown(enable: boolean) {
    return this.restService.post<void>({
      path: ROUTES.controllers.SystemConfigurationService.prepareForShutdown().url,
      authenticate: true,
      data: {
        enable: enable,
      }
    })
  }

  getRestApiEndpointsFromDocumentation() {
    return this.restService.get<RestApiEndpointDescription[]>({
      path: ROUTES.controllers.SystemConfigurationService.getRestApiEndpointsFromDocumentation().url,
      authenticate: true
    })
  }

}
