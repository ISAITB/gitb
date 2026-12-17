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

import {Domain} from './domain';
import {TypedLabelConfig} from './typed-label-config.type';
import {CommunityLimited} from './community-limited';
import {Organisation} from './organisation.type';
import {UserPreferences} from './user-preferences';
import {TagData} from './tag-data';
import {TestFlagForUser} from './test-flag-for-user';
import {DataTranslations} from './data-translations';

export interface Community extends CommunityLimited {

  description?: string;
  selfRegType: number;
  selfRegRestriction: number;
  selfRegToken?: string;
  selfRegTokenHelpText?: string;
  selfRegNotification: boolean;
  interactionNotification: boolean;
  selfRegForceTemplateSelection?: boolean;
  selfRegForceRequiredProperties?: boolean;
  selfRegAllowOrganisationTokens?: boolean;
  selfRegAllowOrganisationTokenManagement?: boolean;
  selfRegForceOrganisationTokenInput?: boolean;
  selfRegJoinExisting?: boolean;
  selfRegJoinAsAdmin?: boolean;
  email?: string;
  domain?: Domain;
  domainId?: number;
  allowCertificateDownload: boolean;
  allowCertificateDownloadAnyStatus?: boolean;
  allowSystemManagement: boolean;
  allowStatementManagement: boolean;
  allowPostTestOrganisationUpdates: boolean;
  allowPostTestSystemUpdates: boolean;
  allowPostTestStatementUpdates: boolean;
  allowAutomationApi?: boolean;
  allowCommunityView: boolean;
  allowUserManagement: boolean;
  allowXmlReports: boolean;
  allowObsoleteSessionDeletion: boolean;
  allowAdminSenderNames: boolean;
  allowOrganisationSenderNames: boolean;
  allowInternalMessages: boolean;
  allowSessionComments: boolean;
  allowOrganisationMessages: boolean;
  apiKey?: string;
  preferences?: UserPreferences
  tags?: TagData[]
  /** The additional (non-default) languages enabled for the community (the Test Bed default always applies). */
  languages?: string[]
  statementDocumentationReportEnabled?: boolean
  testFlags?: TestFlagForUser[]
  /** The translations of the texts of the community (field to language to text). */
  translations?: DataTranslations

  sameDescriptionAsDomain: boolean;
  activeDescription?: string;
  labels?: TypedLabelConfig[];
  selfRegDefaultOrganisationEnabled?: boolean;
  selfRegDefaultOrganisation?: Organisation;
  selfRegEnabled?: boolean;
  selfRegTokenEnabled?: boolean;
  selfRegInstructionsEnabled?: boolean;
  tagForCommunityAdmin?: boolean;
  tagForTestBedAdmin?: boolean;

}
