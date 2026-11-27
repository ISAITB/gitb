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

// Language selection of the server-rendered pages (as in the application's header): the popup opens when hovering the
// indicator or when clicking it (or with the keyboard), in which case it stays open until closed. The choice is recorded
// in the cookie also used by the application.
document.addEventListener('DOMContentLoaded', function () {
    const selector = document.getElementById('languageSelector')
    const indicator = document.getElementById('languageIndicator')
    const popup = document.getElementById('languagePopup')
    if (selector && indicator && popup) {
        let overIndicator = false
        let overPopup = false
        // Whether the popup was opened (or kept open) by a click or the keyboard.
        let pinned = false
        const chevron = indicator.querySelector('.language-expand i')
        const entries = Array.from(popup.querySelectorAll('.language-entry'))
        const isExpanded = function () { return popup.style.display === 'block' }
        // The number of languages from which they are listed in two columns (also in the application's header menu).
        const twoColumnsFrom = 11
        // Displays the popup in two columns if there are enough languages and these fit in the window, otherwise in one. It
        // is aligned to the right of the selector, and moved further to the right if it would otherwise exceed the window.
        const fit = function () {
            const margin = 8
            popup.style.right = ''
            popup.classList.remove('shifted')
            popup.classList.toggle('two-columns', entries.length >= twoColumnsFrom)
            if (popup.offsetWidth > document.documentElement.clientWidth - 2 * margin) {
                popup.classList.remove('two-columns')
            }
            const left = popup.getBoundingClientRect().left
            if (left < margin) {
                popup.style.right = (left - margin) + 'px'
                popup.classList.add('shifted')
            }
        }
        const setExpanded = function (expanded) {
            popup.style.display = expanded ? 'block' : 'none'
            if (expanded) fit()
            indicator.classList.toggle('expanded', expanded)
            indicator.setAttribute('aria-expanded', expanded ? 'true' : 'false')
            chevron.className = expanded ? 'fa-solid fa-angle-down' : 'fa-solid fa-angle-right'
        }
        const close = function (restoreFocus) {
            pinned = false
            overIndicator = false
            overPopup = false
            setExpanded(false)
            if (restoreFocus) indicator.focus()
        }
        const checkToHide = function () {
            setTimeout(function () {
                if (!overIndicator && !overPopup && !pinned) {
                    setExpanded(false)
                }
            }, 5)
        }
        const toggle = function () {
            if (isExpanded() && pinned) {
                close(false)
            } else {
                pinned = true
                setExpanded(true)
            }
        }
        const select = function (entry) {
            const code = entry.getAttribute('data-language')
            if (!code) {
                close(true)
                return
            }
            // The page is reloaded to apply the language: the selector is disabled and shows the pending state until then.
            close(false)
            selector.classList.add('disable-events')
            indicator.querySelector('.language-icon i').className = 'fa-solid fa-spinner fa-spin-override'
            document.cookie = 'ITB-LANGUAGE=' + encodeURIComponent(code) + '; path=/; max-age=31536000; SameSite=Lax'
            document.cookie = 'ITB-LANGUAGE-FLOW=selected; path=/; SameSite=Lax'
            window.location.reload()
        }
        const focusEntry = function (index) { if (entries[index]) entries[index].focus() }
        indicator.addEventListener('mouseenter', function () { overIndicator = true; setExpanded(true) })
        indicator.addEventListener('mouseleave', function () { overIndicator = false; checkToHide() })
        popup.addEventListener('mouseenter', function () { overPopup = true; setExpanded(true) })
        popup.addEventListener('mouseleave', function () { overPopup = false; checkToHide() })
        indicator.addEventListener('click', toggle)
        indicator.addEventListener('keydown', function (event) {
            if (event.key === 'Enter' || event.key === ' ') {
                event.preventDefault()
                toggle()
            } else if (event.key === 'ArrowDown') {
                event.preventDefault()
                pinned = true
                setExpanded(true)
                focusEntry(0)
            } else if (event.key === 'Escape') {
                close(false)
            }
        })
        entries.forEach(function (entry, index) {
            entry.addEventListener('keydown', function (event) {
                switch (event.key) {
                    case 'ArrowDown': event.preventDefault(); focusEntry((index + 1) % entries.length); break
                    case 'ArrowUp': event.preventDefault(); focusEntry((index - 1 + entries.length) % entries.length); break
                    case 'Home': event.preventDefault(); focusEntry(0); break
                    case 'End': event.preventDefault(); focusEntry(entries.length - 1); break
                    case 'ArrowLeft':
                    case 'ArrowRight':
                        event.preventDefault()
                        // The entry next to this one in the other column (if the popup has two).
                        if (popup.classList.contains('two-columns')) {
                            focusEntry(index + (event.key === 'ArrowRight' ? 1 : -1) * Math.ceil(entries.length / 2))
                        }
                        break
                    case 'Escape': event.preventDefault(); close(true); break
                    case 'Tab': close(false); break
                    case 'Enter':
                    case ' ': event.preventDefault(); select(entry); break
                }
            })
            entry.addEventListener('click', function () { select(entry) })
        })
        window.addEventListener('resize', function () {
            if (isExpanded()) fit()
        })
        document.addEventListener('click', function (event) {
            if (isExpanded() && !selector.contains(event.target)) {
                close(false)
            }
        })
    }
})
