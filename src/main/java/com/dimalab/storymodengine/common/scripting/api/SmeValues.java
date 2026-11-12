package com.dimalab.storymodengine.common.scripting.api;

import com.dimalab.storymodengine.common.item.ItemEvents;
import com.dimalab.storymodengine.common.scripting.ast.ArithOp;
import com.dimalab.storymodengine.common.scripting.ast.BinaryOp;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class SmeValues {

    private SmeValues() {
    }

    public static boolean truthy(Object value) {
        if (value == null) return false;
        if (value instanceof Boolean b) return b;
        if (value instanceof Number n) return n.doubleValue() != 0.0;
        if (value instanceof String s) return !s.isEmpty();
        if (value instanceof Entity e) return e.isAlive();
        if (value instanceof ItemEvents.Context c) return !c.stack().isEmpty();
        return true;
    }

    public static String text(Object value) {
        if (value == null) return "";
        if (value instanceof String s) return s;
        if (value instanceof Long || value instanceof Integer) return String.valueOf(((Number) value).longValue());
        if (value instanceof Number n) return number(n.doubleValue());
        if (value instanceof Entity e) return e.getName().getString();
        if (value instanceof Vec3 v) return number(v.x) + " " + number(v.y) + " " + number(v.z);
        if (value instanceof ItemEvents.Context c) return c.stack().getHoverName().getString();
        return String.valueOf(value);
    }

    public static String number(double value) {
        if (value == Math.rint(value) && Math.abs(value) < 1.0e15) return String.valueOf((long) value);
        String text = String.format(Locale.ROOT, "%.2f", value);
        return text.endsWith("0") ? text.substring(0, text.length() - 1) : text;
    }

    public static Object arithmetic(ArithOp op, Object left, Object right) {
        if (op == ArithOp.ADD && (left instanceof String || right instanceof String)) {
            return text(left) + text(right);
        }
        if (left instanceof Vec3 a && right instanceof Vec3 b) {
            return switch (op) {
                case ADD -> a.add(b);
                case SUB -> a.subtract(b);
                default -> a;
            };
        }
        if (!(left instanceof Number) && !(right instanceof Number)) {
            return 0L;
        }
        boolean whole = isWhole(left) && isWhole(right);
        double a = toDouble(left);
        double b = toDouble(right);
        switch (op) {
            case ADD -> {
                return whole ? (Object) (toLong(left) + toLong(right)) : (Object) (a + b);
            }
            case SUB -> {
                return whole ? (Object) (toLong(left) - toLong(right)) : (Object) (a - b);
            }
            case MUL -> {
                return whole ? (Object) (toLong(left) * toLong(right)) : (Object) (a * b);
            }
            case DIV -> {
                if (b == 0.0) return 0L;
                if (whole && toLong(left) % toLong(right) == 0) return toLong(left) / toLong(right);
                return a / b;
            }
            default -> {
                if (b == 0.0) return 0L;
                return whole ? (Object) (toLong(left) % toLong(right)) : (Object) (a % b);
            }
        }
    }

    public static Object negate(Object value) {
        if (isWhole(value)) return -toLong(value);
        if (value instanceof Number n) return -n.doubleValue();
        return 0L;
    }

    public static boolean compare(Object left, Object right, BinaryOp op) {
        if (left instanceof Number && right instanceof Number) {
            return ordering(Double.compare(toDouble(left), toDouble(right)), op);
        }
        if (left instanceof String || right instanceof String) {
            if (left == null || right == null) return op == BinaryOp.NEQ;
            return ordering(text(left).compareTo(text(right)), op);
        }
        if (left instanceof Boolean || right instanceof Boolean) {
            boolean same = truthy(left) == truthy(right);
            return op == BinaryOp.NEQ ? !same : op == BinaryOp.EQ && same;
        }
        boolean same = left == null ? right == null : left.equals(right);
        return op == BinaryOp.NEQ ? !same : op == BinaryOp.EQ && same;
    }

    private static boolean ordering(int cmp, BinaryOp op) {
        return switch (op) {
            case EQ -> cmp == 0;
            case NEQ -> cmp != 0;
            case GT -> cmp > 0;
            case LT -> cmp < 0;
            case GTE -> cmp >= 0;
            case LTE -> cmp <= 0;
            default -> false;
        };
    }

    public static boolean isWhole(Object value) {
        return value instanceof Long || value instanceof Integer || value instanceof Short || value instanceof Byte;
    }

    public static long toLong(Object value) {
        if (value instanceof Number n) return n.longValue();
        if (value instanceof Boolean b) return b ? 1L : 0L;
        if (value instanceof String s) {
            try {
                return (long) Double.parseDouble(s.trim());
            } catch (NumberFormatException e) {
                return 0L;
            }
        }
        return 0L;
    }

    public static double toDouble(Object value) {
        if (value instanceof Number n) return n.doubleValue();
        if (value instanceof Boolean b) return b ? 1.0 : 0.0;
        if (value instanceof String s) {
            try {
                return Double.parseDouble(s.trim());
            } catch (NumberFormatException e) {
                return 0.0;
            }
        }
        return 0.0;
    }

    public static Object normalize(Object value) {
        if (value instanceof Integer || value instanceof Short || value instanceof Byte) return ((Number) value).longValue();
        if (value instanceof Float f) return (double) f;
        return value;
    }

    public static Object coerce(Object value, Class<?> to) {
        if (to == Object.class) return value;
        if (to == String.class) {
            if (value instanceof Entity e) return e.getStringUUID();
            return text(value);
        }
        if (to == boolean.class || to == Boolean.class) return truthy(value);
        if (to == int.class || to == Integer.class) return (int) Math.round(toDouble(value));
        if (to == long.class || to == Long.class) return isWhole(value) ? toLong(value) : Math.round(toDouble(value));
        if (to == double.class || to == Double.class) return toDouble(value);
        if (to == float.class || to == Float.class) return (float) toDouble(value);
        if (to == Vec3.class) {
            if (value instanceof Vec3) return value;
            if (value instanceof Entity e) return e.position();
            return null;
        }
        return to.isInstance(value) ? value : null;
    }

    public static List<Object> expandPositions(List<Object> args) {
        List<Object> out = new ArrayList<>(args.size() + 2);
        for (Object arg : args) {
            if (arg instanceof Vec3 v) {
                out.add(v.x);
                out.add(v.y);
                out.add(v.z);
            } else {
                out.add(arg);
            }
        }
        return out;
    }
}
