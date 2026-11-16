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

/**
 * The translation keys of the names of the user roles (the keys are the values of Constants.USER_ROLE).
 * These are only keys (not translated texts) so that they can safely be defined at module level.
 */
export const USER_ROLE_KEY: {[key: number]: string} = {
  1: 'common.role.administrator',
  2: 'common.role.user',
  3: 'common.role.domainUser',
  4: 'common.role.testBedAdministrator',
  5: 'common.role.communityAdministrator'
}
