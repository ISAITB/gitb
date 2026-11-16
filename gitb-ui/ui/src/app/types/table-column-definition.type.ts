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

export interface TableColumnDefinition {

    field: string,
    title: string,
    iconFn?: (columnData: any) => string,
    iconTooltipFn?: (columnData: any) => string,
    /** Optional per-row colour override for `iconFn`'s icon (e.g. a flag's configured colour). */
    iconColourFn?: (columnData: any) => string,
    /** Optional text label rendered alongside `iconFn`'s icon (e.g. a flag's name next to its coloured icon). */
    iconLabelFn?: (columnData: any) => string,
    headerClass?: string,
    cellClass?: string,
    sortable?: boolean,
    order?: 'asc'|'desc'|null
    /** Header-less flag/value column rendered at the right of the row (before the row buttons), see app-marker-icon and app-value-pill. */
    marker?: boolean
    pillFn?: (columnData: any) => {text: string, variant?: 'neutral'|'info'|'success'|'warning'|'danger', tooltip?: string}|undefined
    /** As `pillFn` but for a cell with several pills (shown in the given order). */
    pillsFn?: (columnData: any) => {text: string, variant?: 'neutral'|'info'|'success'|'warning'|'danger', tooltip?: string}[]
    /** For `iconFn` columns: the icon is shown after the label (instead of before it). */
    iconAfter?: boolean
    tag?: boolean
    tagIcon?: string
    tagTooltip?: string
    tagData?: boolean

}
