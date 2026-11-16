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

function setupLoginOptionElement(elementId, parameter) {
    let loginElement = document.getElementById(elementId);
    if (loginElement) {
        loginElement.onclick = function () {
            option(parameter)
        }
    }
}
function option(value) {
    if (value) {
        document.cookie = 'LOGIN_OPTION='+value+";Path=/;SameSite=Strict";
    } else {
        document.cookie = 'LOGIN_OPTION=none;Path=/;SameSite=Strict';
    }
    // Record that this tab was entered before login (see the Angular LanguageService.markEnteredBeforeLogin).
    try {
        sessionStorage.setItem('itb-language-pre-login', 'true');
    } catch (e) {
        // Storage not available.
    }
    let contextPath = document.getElementById('ctx-div').textContent;
    window.location.href = contextPath+'app';
}
function eraseCookies() {
    if (sessionStorage) {
        sessionStorage.clear();
    }
    let cookiePath = document.getElementById('cp-div').textContent;
    document.cookie = 'LOGIN_OPTION=;Path=/;SameSite=Strict;expires=Thu, 01 Jan 1970 00:00:01 GMT;';
    document.cookie = 'ITB_REQUESTED_URL=;expires=Thu, 01 Jan 1970 00:00:01 GMT;';
}
$(document).ready(function() {
    eraseCookies();
    setupLoginOptionElement('loginOption');
    setupLoginOptionElement('linkOption', 'link');
    setupLoginOptionElement('registerOption', 'register');
    setupLoginOptionElement('demoOption', 'demo');
    setupLoginOptionElement('migrateOption', 'migrate');
});
