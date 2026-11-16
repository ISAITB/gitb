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

import {WelcomeTexts} from './welcome-texts';
import {translate} from '../services/i18n.service';

export interface WelcomeTextInfo {
  key: keyof WelcomeTexts
  id: string
  label: string
  tooltip: string
}

/**
 * The configurable welcome page plain text values (the banner title plus the option card texts), in
 * the order in which they are displayed on the welcome page settings form. All are always shown, even
 * when the corresponding card is not currently displayed (see each tooltip for its display condition).
 */
export const WELCOME_TEXT_INFOS: WelcomeTextInfo[] = [
  { key: 'title', id: 'welcomeTitle',
    get label() { return translate('welcomeText.title') },
    get tooltip() { return translate('welcomeText.titleTooltip') } },
  { key: 'logInCardTitle', id: 'welcomeLogInCardTitle',
    get label() { return translate('welcomeText.logInCardTitle') },
    get tooltip() { return translate('welcomeText.logInCardTitleTooltip') } },
  { key: 'logInCardContent', id: 'welcomeLogInCardContent',
    get label() { return translate('welcomeText.logInCardContent') },
    get tooltip() { return translate('welcomeText.logInCardContentTooltip') } },
  { key: 'confirmRoleCardTitle', id: 'welcomeConfirmRoleCardTitle',
    get label() { return translate('welcomeText.confirmRoleCardTitle') },
    get tooltip() { return translate('welcomeText.confirmRoleCardTitleTooltip') } },
  { key: 'confirmRoleCardContent', id: 'welcomeConfirmRoleCardContent',
    get label() { return translate('welcomeText.confirmRoleCardContent') },
    get tooltip() { return translate('welcomeText.confirmRoleCardContentTooltip') } },
  { key: 'registerCardTitle', id: 'welcomeRegisterCardTitle',
    get label() { return translate('welcomeText.registerCardTitle') },
    get tooltip() { return translate('welcomeText.registerCardTitleTooltip') } },
  { key: 'registerCardContent', id: 'welcomeRegisterCardContent',
    get label() { return translate('welcomeText.registerCardContent') },
    get tooltip() { return translate('welcomeText.registerCardContentTooltip') } },
  { key: 'demoCardTitle', id: 'welcomeDemoCardTitle',
    get label() { return translate('welcomeText.demoCardTitle') },
    get tooltip() { return translate('welcomeText.demoCardTitleTooltip') } },
  { key: 'demoCardContent', id: 'welcomeDemoCardContent',
    get label() { return translate('welcomeText.demoCardContent') },
    get tooltip() { return translate('welcomeText.demoCardContentTooltip') } }
]
