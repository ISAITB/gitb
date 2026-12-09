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

package com.gitb.reports.dto.tar;

import java.util.List;

public class ContextItem {

    private final String key;
    private final String value;
    private final String level;
    private final boolean skipEscape;
    private final List<ContextItem> items;
    // Content displayed inline (see ReportGenerator): an image (the URI of a file) with its display size, or preformatted text.
    private String imageUri;
    private int imageWidth;
    private int imageHeight;
    private boolean preformatted;

    public static ContextItem image(String key, String level, String imageUri, int width, int height) {
        var item = new ContextItem(key, null, level, false, null);
        item.imageUri = imageUri;
        item.imageWidth = width;
        item.imageHeight = height;
        return item;
    }

    public static ContextItem text(String key, String value, String level, boolean skipEscape, boolean preformatted) {
        var item = new ContextItem(key, value, level, skipEscape, null);
        item.preformatted = preformatted;
        return item;
    }

    public String getImageUri() {
        return imageUri;
    }

    public int getImageWidth() {
        return imageWidth;
    }

    public int getImageHeight() {
        return imageHeight;
    }

    /**
     * Whether this item or one of its descendants is an image displayed inline (used to keep it, and its label, on one page).
     */
    public boolean isWithImage() {
        return imageUri != null || (items != null && items.stream().anyMatch(ContextItem::isWithImage));
    }

    public boolean isPreformatted() {
        return preformatted;
    }

    public ContextItem(String key, String value, String level, boolean skipEscape) {
        this(key, value, level, skipEscape, null);
    }

    public ContextItem(String key, List<ContextItem> items) {
        this(key, null, null, false, items);
    }

    private ContextItem(String key, String value, String level, boolean skipEscape, List<ContextItem> items) {
        this.key = key;
        this.value = value;
        this.items = items;
        this.skipEscape = skipEscape;
        this.level = level;
    }

    public String getKey() {
        return key;
    }

    public String getValue() {
        return value;
    }

    public String getLevel() {
        return level;
    }

    public String getStyleLevel() {
        if (level == null) {
            return "normal";
        } else {
            return level.toLowerCase();
        }
    }

    public boolean isSkipEscape() {
        return skipEscape;
    }

    public List<ContextItem> getItems() {
        return items;
    }

}
