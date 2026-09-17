package com.dimalab.storymodengine.common.scripting.persistence;

import com.dimalab.storymodengine.common.scripting.ast.SmeValueType;

public record SmeValue(SmeValueType type, boolean boolVal, long intVal, double doubleVal, String stringVal) {

    public static SmeValue ofBool(boolean v) {
        return new SmeValue(SmeValueType.BOOL, v, 0, 0, "");
    }

    public static SmeValue ofInt(long v) {
        return new SmeValue(SmeValueType.INT, false, v, 0, "");
    }

    public static SmeValue ofDouble(double v) {
        return new SmeValue(SmeValueType.DOUBLE, false, 0, v, "");
    }

    public static SmeValue ofString(String v) {
        return new SmeValue(SmeValueType.STRING, false, 0, 0, v);
    }

    public static SmeValue zeroOf(SmeValueType type) {
        return switch (type) {
            case BOOL -> ofBool(false);
            case INT -> ofInt(0);
            case DOUBLE -> ofDouble(0);
            case STRING -> ofString("");
        };
    }

    public Object asObject() {
        return switch (type) {
            case BOOL -> boolVal;
            case INT -> intVal;
            case DOUBLE -> doubleVal;
            case STRING -> stringVal;
        };
    }
}
