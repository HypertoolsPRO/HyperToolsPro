package com.dsh.pillmaster;

import android.content.Context;
import android.view.View;

/** 新 Compose 界面访问旧「状态栏与手势栏」实现的窄接口。 */
public final class StatusGestureBridge {
    private StatusGestureBridge() {
    }

    public static void pushCutout(Context context, Cfg cfg) {
        try {
            CutoutClient.push(context, cfg);
        } catch (Throwable ignored) {
        }
    }

    public static boolean requestRoot() {
        try {
            return Sh.requestRoot();
        } catch (Throwable t) {
            return false;
        }
    }

    public static String execRoot(String command) {
        try {
            return Sh.exec(command);
        } catch (Throwable t) {
            return "";
        }
    }

    public static boolean runRoot(String command) {
        try {
            return Sh.run(command);
        } catch (Throwable t) {
            return false;
        }
    }

    public static View createGesturePreview(Context context, Cfg cfg) {
        Ui.init(context);
        PreviewView view = new PreviewView(context);
        view.setCfg(cfg);
        return view;
    }

    public static void updateGesturePreview(View view, Cfg cfg) {
        if (view instanceof PreviewView) {
            Ui.init(view.getContext());
            ((PreviewView) view).setCfg(cfg);
        }
    }

    public static View createCutoutPreview(Context context, Cfg cfg) {
        Ui.init(context);
        CutoutPreviewView view = new CutoutPreviewView(context);
        view.setCfg(cfg);
        return view;
    }

    public static void updateCutoutPreview(View view, Cfg cfg) {
        if (view instanceof CutoutPreviewView) {
            Ui.init(view.getContext());
            ((CutoutPreviewView) view).setCfg(cfg);
        }
    }
}
