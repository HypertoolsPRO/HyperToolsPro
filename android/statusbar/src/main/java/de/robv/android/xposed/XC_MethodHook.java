package de.robv.android.xposed;

import java.lang.reflect.Member;

public abstract class XC_MethodHook {
    public static final int PRIORITY_DEFAULT = 50;

    public static class MethodHookParam {
        public Member method;
        public Object thisObject;
        public Object[] args;
        private Object result;
        private Throwable throwable;
        private boolean returnEarly;
        private final java.util.HashMap<String, Object> extras = new java.util.HashMap<>();

        public Object getResult() { return result; }
        public void setResult(Object r) { result = r; returnEarly = true; }
        public Throwable getThrowable() { return throwable; }
        public void setThrowable(Throwable t) { throwable = t; }
        public boolean hasThrowable() { return throwable != null; }
        public Object getObjectExtra(String k) { return extras.get(k); }
        public void setObjectExtra(String k, Object v) { if (v == null) extras.remove(k); else extras.put(k, v); }
    }

    public static final class Unhook {
        private final io.github.libxposed.api.XposedInterface.HookHandle handle;
        Unhook(io.github.libxposed.api.XposedInterface.HookHandle h) { this.handle = h; }
        public void unhook() {
            try { if (handle != null) handle.unhook(); } catch (Throwable ignored) { }
        }
    }

    protected void beforeHookedMethod(MethodHookParam param) throws Throwable { }
    protected void afterHookedMethod(MethodHookParam param) throws Throwable { }

    final Object run(Object thisObject, Object[] args, java.lang.reflect.Member member,
                     java.util.function.Supplier<Object> proceed) throws Throwable {
        MethodHookParam p = new MethodHookParam();
        p.method = member;
        p.thisObject = thisObject;
        p.args = args == null ? new Object[0] : args.clone();
        beforeHookedMethod(p);
        if (p.returnEarly) return p.result;
        Object r = proceed.get();
        p.result = r;
        afterHookedMethod(p);
        return p.result;
    }
}
