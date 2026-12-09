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

package com.gitb.reports;

import java.nio.file.Path;

/**
 * Locates the content that a report context value refers to when the value is not the content itself: either a
 * "___[[uuid]]___" pointer to a large value stored by the calling application, or a resolved "[file name]" reference.
 */
@FunctionalInterface
public interface FileReferenceResolver {

    /**
     * @param reference The value found in the report context.
     * @return The file holding the referenced content, or null if the reference is unknown. The file is only read (never
     * modified or deleted) by the report generator.
     */
    Path resolve(String reference);

}
