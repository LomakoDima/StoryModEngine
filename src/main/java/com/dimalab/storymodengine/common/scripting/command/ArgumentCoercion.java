package com.dimalab.storymodengine.common.scripting.command;

import com.dimalab.storymodengine.common.scripting.ast.SmeValueType;

public final class ArgumentCoercion {

    private ArgumentCoercion() {
    }

    public static boolean isCoercible(SmeValueType from, Class<?> to) {
        return switch (from) {
            case BOOL -> to == boolean.class || to == Boolean.class;
            case INT -> to == int.class || to == Integer.class || to == long.class || to == Long.class
                    || to == double.class || to == Double.class || to == float.class || to == Float.class;
            case DOUBLE -> to == double.class || to == Double.class || to == float.class || to == Float.class;
            case STRING -> to == String.class;
        };
    }

    public static Object coerce(Object value, Class<?> to) {
        if (to == String.class) {
            return String.valueOf(value);
        }
        if (to == boolean.class || to == Boolean.class) {
            return value;
        }
        if (to == int.class || to == Integer.class) {
            return ((Number) value).intValue();
        }
        if (to == long.class || to == Long.class) {
            return ((Number) value).longValue();
        }
        if (to == double.class || to == Double.class) {
            return ((Number) value).doubleValue();
        }
        if (to == float.class || to == Float.class) {
            return ((Number) value).floatValue();
        }
        throw new IllegalArgumentException("Unsupported @StoryCommand coercion target: " + to);
    }
}
