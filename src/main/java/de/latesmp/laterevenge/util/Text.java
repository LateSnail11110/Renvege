package de.latesmp.laterevenge.util;

import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

public final class Text {
    private static final LegacyComponentSerializer LEGACY =
            LegacyComponentSerializer.builder().character('&').hexColors().build();

    private Text() {
    }

    public static String fill(String template, Map<String, String> placeholders) {
        String result = template;
        for (Map.Entry<String, String> entry : placeholders.entrySet()) {
            result = result.replace("{" + entry.getKey() + "}", entry.getValue());
        }
        return result;
    }

    public static Component parse(String text) {
        return LEGACY.deserialize(text.replace('§', '&'));
    }

    /** Für Item-Namen und Lore: ohne die Standard-Kursivschrift. */
    public static Component item(String text) {
        return Component.empty().decoration(TextDecoration.ITALIC, false).append(parse(text));
    }
}
