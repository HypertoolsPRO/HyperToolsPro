package com.dsh.pillmaster;

/** 可选的界面文案本地化回调；App 进程在启动时注入，Hook 进程未注入时保留中文原文。 */
public final class ModuleText {
    public interface Localizer {
        String tr(String source);
    }

    private static volatile Localizer localizer;

    private ModuleText() {
    }

    public static void setLocalizer(Localizer value) {
        localizer = value;
    }

    public static String tr(String source) {
        Localizer value = localizer;
        if (value != null) {
            try {
                String localized = value.tr(source);
                if (localized != null) {
                    return localized;
                }
            } catch (Throwable ignored) {
            }
        }
        return source;
    }
}
