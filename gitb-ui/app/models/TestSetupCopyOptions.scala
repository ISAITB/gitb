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

package models

/**
 * The parts of an organisation's or system's test setup to copy. Each selected part replaces the target's one, with
 * unselected parts being left as they are.
 *
 * The organisation properties and systems apply only to organisations. For organisations, the system properties and
 * conformance statements apply to the copied systems and are therefore ignored if systems are not copied.
 */
case class TestSetupCopyOptions(organisationProperties: Boolean = false,
                                systems: Boolean = false,
                                systemProperties: Boolean = false,
                                statements: Boolean = false,
                                private val statementConfigurationsRequested: Boolean = false) {

  /** Statement configurations can only be copied along with the conformance statements they belong to. */
  val statementConfigurations: Boolean = statements && statementConfigurationsRequested

}

object TestSetupCopyOptions {

  val All: TestSetupCopyOptions = TestSetupCopyOptions(organisationProperties = true, systems = true, systemProperties = true, statements = true, statementConfigurationsRequested = true)
  val Nothing: TestSetupCopyOptions = TestSetupCopyOptions()

}
