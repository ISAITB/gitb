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

// Language selection of the server-rendered pages: the popup opens when hovering the indicator (as for the application's
// header) and the choice is recorded in the cookie also used by the application.
document.addEventListener('DOMContentLoaded', function () {
    const indicator = document.getElementById('languageIndicator')
    const popup = document.getElementById('languagePopup')
    if (indicator && popup) {
        let overIndicator = false
        let overPopup = false
        const chevron = indicator.querySelector('.language-expand i')
        const setExpanded = function (expanded) {
            popup.style.display = expanded ? 'block' : 'none'
            indicator.classList.toggle('expanded', expanded)
            chevron.className = expanded ? 'fa-solid fa-angle-down' : 'fa-solid fa-angle-right'
        }
        const checkToHide = function () {
            setTimeout(function () {
                if (!overIndicator && !overPopup) {
                    setExpanded(false)
                }
            }, 5)
        }
        indicator.addEventListener('mouseenter', function () { overIndicator = true; setExpanded(true) })
        indicator.addEventListener('mouseleave', function () { overIndicator = false; checkToHide() })
        popup.addEventListener('mouseenter', function () { overPopup = true; setExpanded(true) })
        popup.addEventListener('mouseleave', function () { overPopup = false; checkToHide() })
        popup.querySelectorAll('.language-entry.selectable').forEach(function (entry) {
            entry.addEventListener('click', function () {
                document.cookie = 'ITB-LANGUAGE=' + encodeURIComponent(entry.getAttribute('data-language')) + '; path=/; max-age=31536000; SameSite=Lax'
                document.cookie = 'ITB-LANGUAGE-FLOW=selected; path=/; SameSite=Lax'
                window.location.reload()
            })
        })
    }
})
