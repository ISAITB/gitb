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

import models.Enums.HomePageType

object UserPreferences {

  def createDefault(userId: Long): UserPreferences = {
    UserPreferences(0L, menuCollapsed = true, statementsCollapsed = false, Constants.defaultLimit.toShort, HomePageType.LANDING_PAGE.id.toShort, "", "", statementsListView = false, messagesSplitView = false, userId)
  }

  def fromCommunityDefaults(userId: Long, defaults: UserPreferenceDefaults): UserPreferences = {
    UserPreferences(0L, menuCollapsed = defaults.menuCollapsed, statementsCollapsed = defaults.statementsCollapsed, defaults.pageSize, defaults.homePageType, defaults.ownSessions, defaults.allSessions, statementsListView = defaults.statementsListView, messagesSplitView = defaults.messagesSplitView, userId)
  }

}

case class UserPreferences(id: Long, menuCollapsed: Boolean, statementsCollapsed: Boolean, pageSize: Short, homePageType: Short, ownSessions: String, allSessions: String, statementsListView: Boolean, messagesSplitView: Boolean, user: Long, language: Option[String] = None) extends UserPreferenceBase
