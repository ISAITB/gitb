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

package com.gitb.types;

import java.util.Optional;

/**
 * A map holding the texts of a translation bundle (TDL "translations" element) for the language of a test session.
 * <p>
 * A bundle declared by a scriptlet or a test case may extend one of the same name that is inherited (from the caller or
 * from the test suite). A key that is not found in this bundle is then looked up in the inherited one. A key that is
 * not found at all resolves to the key itself, so that a missing text is visible without making the session fail.
 */
public class TranslationMapType extends MapType {

    private final TranslationMapType parent;

    /**
     * @param parent The inherited bundle of the same name (null if there is none).
     */
    public TranslationMapType(TranslationMapType parent) {
        this.parent = parent;
    }

    @Override
    public DataType getItem(String key) {
        DataType item = super.getItem(key);
        if (item == null) {
            item = (parent == null) ? null : parent.getFoundItem(key);
        }
        if (item == null) {
            // Not found anywhere: the key is the text.
            item = new StringType(key);
        }
        return item;
    }

    @Override
    public Optional<DataType> getItemOptional(String key) {
        return Optional.ofNullable(getFoundItem(key));
    }

    private DataType getFoundItem(String key) {
        DataType item = super.getItem(key);
        if (item == null && parent != null) {
            item = parent.getFoundItem(key);
        }
        return item;
    }

}
