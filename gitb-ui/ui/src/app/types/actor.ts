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

import { BadgesInfo } from "../components/manage-badges/badges-info"
import { DataTranslations } from "./data-translations"
import { EntityWithId } from "./entity-with-id"

export interface Actor extends EntityWithId {

    actorId: string
    name: string
    description?:string
    documentation?: string
    reportMetadata?: string
    hidden: boolean
    default: boolean
    // Whether the actor is archived, because of its own setting or that of its specification.
    archived?: boolean
    // The actor's own archival setting.
    actorArchived?: boolean
    specificationArchived?: boolean
    displayOrder?:number
    specification: number
    apiKey?: string
    badges?: BadgesInfo
    translations?: DataTranslations

}
