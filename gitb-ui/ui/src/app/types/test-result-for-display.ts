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

import {SessionData} from 'src/app/components/diagram/test-session-presentation/session-data';
import {NavigationControlsConfig} from 'src/app/components/navigation-controls/navigation-controls-config';

export interface TestResultForDisplay extends SessionData {

    domain?: string,
    domainId?: number
    specification?: string,
    specificationId?: number,
    actor?: string,
    actorId?: number,
    organization?: string,
    organizationId?: number,
    system?: string,
    systemId?: number,
    community?: string,
    startTime: string,
    obsolete: boolean,
    testSuiteId?: number,
    testCaseId?: number,
    deletePending?: boolean,
    exportPending?: boolean,
    actionPending?: boolean,
    optionPending?: boolean,
    checked?: boolean,
    communityId?: number
    flagId?: number
    /** The session's language (code in capitals and name), only set when it should be shown (differs from the UI language). */
    languageDisplay?: {code: string, name: string}
    /** Precomputed (colour, name) for the optional "Flag" column - avoids a lookup in the column's
     * render functions, which only ever receive a single field's value (see session-columns.service.ts). */
    flagDisplay?: {colour: string, name: string}

    commentsPending?: boolean
    commentsLoaded?: boolean
    hasComments?: boolean

    // Precomputed/cached display state (avoids per-change-detection work in the session table template).
    rowClass?: string
    navigationConfig?: NavigationControlsConfig
    // Cached @for track key (session|result). Recomputed only when the result changes in-place.
    trackKey?: string

}
