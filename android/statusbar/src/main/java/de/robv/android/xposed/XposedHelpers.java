package de.robv.android.xposed;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

public final class XposedHelpers {
    private XposedHelpers() { }

    public static Class<?> findClass(String name, ClassLoader cl) throws ClassNotFoundException {
        return Class.forName(name, false, cl == null ? ClassLoader.getSystemClassLoader() : cl);
    }

    public static Class<?> findClassIfExists(String name, ClassLoader cl) {
        try { return findClass(name, cl); } catch (Throwable t) { return null; }
    }

    public static Field findField(Class<?> cls, String name) {
        for (Class<?> c = cls; c != null; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (Throwable ignored) { }
        }
        throw new NoSuchFieldError(name);
    }

    public static Object getObjectField(Object obj, String name) {
        try { return findField(obj.getClass(), name).get(obj); }
        catch (Throwable t) { throw new RuntimeException(t); }
    }

    public static void setObjectField(Object obj, String name, Object v) {
        try { findField(obj.getClass(), name).set(obj, v); }
        catch (Throwable t) { throw new RuntimeException(t); }
    }

    public static Object getStaticObjectField(Class<?> cls, String name) {
        try { return findField(cls, name).get(null); }
        catch (Throwable t) { throw new RuntimeException(t); }
    }

    public static void setStaticObjectField(Class<?> cls, String name, Object v) {
        try { findField(cls, name).set(null, v); }
        catch (Throwable t) { throw new RuntimeException(t); }
    }

    public static boolean getBooleanField(Object obj, String name) {
        try { return findField(obj.getClass(), name).getBoolean(obj); }
        catch (Throwable t) { throw new RuntimeException(t); }
    }

    public static void setBooleanField(Object obj, String name, boolean v) {
        try { findField(obj.getClass(), name).setBoolean(obj, v); }
        catch (Throwable t) { throw new RuntimeException(t); }
    }

    public static Object callMethod(Object obj, String name, Object... args) {
        try {
            Method m = findMethod(obj.getClass(), name, args);
            return m.invoke(obj, args);
        } catch (Throwable t) { throw new RuntimeException(t); }
    }

    public static Object callStaticMethod(Class<?> cls, String name, Object... args) {
        try {
            Method m = findMethod(cls, name, args);
            return m.invoke(null, args);
        } catch (Throwable t) { throw new RuntimeException(t); }
    }

    private static Method findMethod(Class<?> cls, String name, Object[] args) {
        int n = args == null ? 0 : args.length;
        for (Class<?> c = cls; c != null; c = c.getSuperclass()) {
            for (Method m : c.getDeclaredMethods()) {
                if (!m.getName().equals(name) || m.getParameterCount() != n) continue;
                m.setAccessible(true);
                Class<?>[] pt = m.getParameterTypes();
                boolean ok = true;
                for (int i = 0; i < n; i++) {
                    if (args[i] == null) continue;
                    if (!box(pt[i]).isInstance(args[i])) { ok = false; break; }
                }
                if (ok) return m;
            }
        }
        throw new NoSuchMethodError(name);
    }

    private static Class<?> box(Class<?> c) {
        if (!c.isPrimitive()) return c;
        if (c == int.class) return Integer.class;
        if (c == long.class) return Long.class;
        if (c == boolean.class) return Boolean.class;
        if (c == float.class) return Float.class;
        if (c == double.class) return Double.class;
        if (c == short.class) return Short.class;
        if (c == byte.class) return Byte.class;
        if (c == char.class) return Character.class;
        return c;
    }

    public static XC_MethodHook.Unhook findAndHookMethod(Class<?> cls, String name,
            Object... args) {
        XC_MethodHook cb = null;
        Class<?>[] types = new Class<?>[0];
        if (args != null && args.length > 0) {
            Object last = args[args.length - 1];
            if (last instanceof XC_MethodHook) {
                cb = (XC_MethodHook) last;
                types = new Class<?>[args.length - 1];
                for (int i = 0; i < types.length; i++) {
                    Object o = args[i];
                    types[i] = o instanceof Class ? (Class<?>) o : (o == null ? Object.class : o.getClass());
                }
            }
        }
        if (cb == null) return null;
        try {
            Method m = null;
            for (Class<?> c = cls; c != null && m == null; c = c.getSuperclass()) {
                try { m = c.getDeclaredMethod(name, types); } catch (NoSuchMethodException ignored) { }
            }
            if (m == null) throw new NoSuchMethodException(name);
            return XposedBridge.hookMethod(m, cb);
        } catch (Throwable t) {
            XposedBridge.log("findAndHookMethod failed: " + cls.getName() + "#" + name + " " + t);
            return null;
        }
    }
}
