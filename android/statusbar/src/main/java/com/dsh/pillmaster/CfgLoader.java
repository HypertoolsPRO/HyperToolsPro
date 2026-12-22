package com.dsh.pillmaster;

import android.content.Context;
import android.content.SharedPreferences;

import de.robv.android.xposed.XSharedPreferences;

import java.io.File;
import java.util.Map;
import java.util.Set;

/** 被注入进程里读配置：优先 /data/data/<pkg>/shared_prefs，其次外部副本。 */
public final class CfgLoader {

    private CfgLoader() {
    }

    public static Cfg load() {
        return load(null);
    }

    public static Cfg load(Context context) {
        Cfg def = Cfg.defaults();
        try {
            File f = new File("/data/data/" + PrefStore.PKG + "/shared_prefs/" + PrefStore.EXT_SUB);
            if (f.exists() && f.canRead()) {
                XSharedPreferences x = new XSharedPreferences(f);
                x.reload();
                Cfg c = def.copy();
                c.read(new Adapter(x));
                return c;
            }
        } catch (Throwable t) {
            Xlog.d("cfg", "XSharedPreferences 读取失败: " + t);
        }
        try {
            File f = new File("/storage/emulated/0/Android/media/" + PrefStore.PKG + "/" + PrefStore.EXT_SUB);
            if (f.exists() && f.canRead()) {
                XSharedPreferences x = new XSharedPreferences(f);
                x.reload();
                Cfg c = def.copy();
                c.read(new Adapter(x));
                Xlog.i("cfg", "使用外部配置副本");
                return c;
            }
        } catch (Throwable t) {
            Xlog.d("cfg", "外部配置读取失败: " + t);
        }
        return def;
    }

    private static final class Adapter implements SharedPreferences {
        private final XSharedPreferences x;

        Adapter(XSharedPreferences x) {
            this.x = x;
        }

        public Map<String, ?> getAll() {
            return null;
        }

        public String getString(String k, String d) {
            return x.getString(k, d);
        }

        public Set<String> getStringSet(String k, Set<String> d) {
            return d;
        }

        public int getInt(String k, int d) {
            return x.getInt(k, d);
        }

        public long getLong(String k, long d) {
            return x.getLong(k, d);
        }

        public float getFloat(String k, float d) {
            return x.getFloat(k, d);
        }

        public boolean getBoolean(String k, boolean d) {
            return x.getBoolean(k, d);
        }

        public boolean contains(String k) {
            return x.contains(k);
        }

        public Editor edit() {
            throw new UnsupportedOperationException();
        }

        public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) {
        }

        public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) {
        }
    }
}
