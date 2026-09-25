package com.dimalab.storymodengine.common.vfx;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

public final class VfxParams {

    private VfxParams() {
    }

    public static Map<String, Double> parse(String text) {
        if (text == null || text.isBlank()) {
            return Collections.emptyMap();
        }
        Map<String, Double> result = new LinkedHashMap<>();
        for (String token : text.trim().split("\\s+")) {
            int eq = token.indexOf('=');
            if (eq <= 0 || eq == token.length() - 1) {
                throw new IllegalArgumentException("Expected name=value, got '" + token + "'");
            }
            result.put(token.substring(0, eq), parseValue(token.substring(eq + 1)));
        }
        return result;
    }

    public static double parseValue(String raw) {
        String value = raw.trim();
        if (value.startsWith("#")) {
            return color(value);
        }
        try {
            return Double.parseDouble(value);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("'" + raw + "' is neither a number nor a #RRGGBB color");
        }
    }

    public static double color(String hex) {
        String digits = hex.startsWith("#") ? hex.substring(1) : hex;
        long parsed = Long.parseLong(digits.toLowerCase(Locale.ROOT), 16);
        int argb = switch (digits.length()) {
            case 6 -> (int) (0xFF000000L | parsed);
            case 8 -> (int) parsed;
            default -> throw new IllegalArgumentException("Bad color '" + hex + "'");
        };
        return argb;
    }
}
