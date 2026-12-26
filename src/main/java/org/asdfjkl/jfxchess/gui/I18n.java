package org.asdfjkl.jfxchess.gui;

import java.util.Locale;
import java.util.ResourceBundle;

public final class I18n {

    private static ResourceBundle messages;

    private I18n() {
    }

    public static void setLanguage(String language) {
        Locale locale = "es".equalsIgnoreCase(language)
                ? Locale.forLanguageTag("es")
                : Locale.ENGLISH;

        messages = ResourceBundle.getBundle(
                "messages",
                locale,
                ResourceBundle.Control.getNoFallbackControl(
                        ResourceBundle.Control.FORMAT_DEFAULT
                )
        );
    }

    public static String tr(String key) {
        if (messages == null) {
            setLanguage("en");
        }

        return messages.containsKey(key)
                ? messages.getString(key)
                : key;
    }
}
