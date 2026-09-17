package com.dimalab.storymodengine.common.content;

import java.util.Locale;

final class ContentIds {

    private ContentIds() {
    }

    static String fromFieldName(String fieldName) {
        return fieldName.toLowerCase(Locale.ROOT);
    }
}
