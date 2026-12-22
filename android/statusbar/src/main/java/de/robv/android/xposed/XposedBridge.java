package de.robv.android.xposed;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.Set;

import io.github.libxposed.api.XposedInterface;

public final class XposedBridge {
    public static volatile XposedInterface XP;

    private XposedBridge() { }

    public static void log(String s) {
        if (XP != null) XP.log(4, "Xposed", s);
        else android.util.Log.i("Xposed", s);
    }

    public static void log(Throwable t) {
        log(t == null ? "null" : android.util.Log.getStackTraceString(t));
    }

    public static Set<XC_MethodHook.Unhook> hookAllMethods(Class<?> cls, String name, XC_MethodHook cb) {
        Set<XC_MethodHook.Unhook> out = new HashSet<>();
        for (Method m : cls.getDeclaredMethods()) {
            if (!m.getName().equals(name)) continue;
            XC_MethodHook.Unhook u = hookMethod(m, cb);
            if (u != null) out.add(u);
        }
        return out;
    }

    public static Set<XC_MethodHook.Unhook> hookAllConstructors(Class<?> cls, XC_MethodHook cb) {
        Set<XC_MethodHook.Unhook> out = new HashSet<>();
        for (Constructor<?> c : cls.getDeclaredConstructors()) {
            XC_MethodHook.Unhook u = hookMethod(c, cb);
            if (u != null) out.add(u);
        }
        return out;
    }

    public static XC_MethodHook.Unhook hookMethod(java.lang.reflect.Member m, XC_MethodHook cb) {
        if (XP == null || !(m instanceof java.lang.reflect.Executable)) return null;
        try {
            XposedInterface.HookHandle h = XP.hook((java.lang.reflect.Executable) m).intercept(chain -> {
                final Object[] args = chain.getArgs() == null ? new Object[0]
                        : chain.getArgs().toArray();
                return cb.run(chain.getThisObject(), args, chain.getExecutable(),
                        () -> {
                            try {
                                return chain.proceed(args);
                            } catch (Throwable t) {
                                throw new RuntimeException(t);
                            }
                        });
            });
            return new XC_MethodHook.Unhook(h);
        } catch (Throwable t) {
            log("hook failed: " + m + " " + t);
            return null;
        }
    }
}
