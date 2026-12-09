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

package models.statement

/**
 * How conformance statements of archived specifications and actors are treated in a search.
 */
object ArchivedStatements extends Enumeration {

  val Exclude, Include, Only = Value

  // The value of the status filter through which archived statements are requested.
  val StatusFilterValue = "ARCHIVED"

  /**
   * Determine from a status filter the treatment of archived statements and the remaining result statuses to filter on.
   * Archived statements are only ever returned to administrators.
   */
  def fromStatusFilter(status: Option[List[String]], isAdmin: Boolean): (ArchivedStatements.Value, Option[List[String]]) = {
    val results = status.map(_.filterNot(_ == StatusFilterValue)).filter(_.nonEmpty)
    val archived = if (!isAdmin || !status.exists(_.contains(StatusFilterValue))) {
      Exclude
    } else if (results.isEmpty) {
      Only
    } else {
      Include
    }
    (archived, results)
  }

}
