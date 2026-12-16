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

/** A recipient descriptor submitted when composing a message - see Constants.MESSAGE_TARGET_TYPE and
 * the matching models.Enums.MessageTargetType on the backend, which resolves and authorises these. */
export interface MessageTarget {

    targetType: number
    communityId?: number
    organisationId?: number
    // If set, the message is addressed only to these users of the described organisation(s).
    userIds?: number[]

}
