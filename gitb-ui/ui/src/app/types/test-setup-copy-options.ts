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
 * The parts of an organisation's or system's test setup to copy. The organisation properties and systems apply only
 * to organisations.
 */
export interface TestSetupCopyOptions {

  organisationProperties: boolean
  systems: boolean
  systemProperties: boolean
  statements: boolean
  statementConfigurations: boolean

}

export function noTestSetupCopyOptions(): TestSetupCopyOptions {
  return { organisationProperties: false, systems: false, systemProperties: false, statements: false, statementConfigurations: false }
}

/** The request parameters through which the options are sent to the server. */
export function testSetupCopyParameters(options: TestSetupCopyOptions) {
  return {
    org_params: options.organisationProperties,
    copy_systems: options.systems,
    sys_params: options.systemProperties,
    copy_statements: options.statements,
    stm_params: options.statementConfigurations
  }
}
