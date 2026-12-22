package de.robv.android.xposed;

import android.util.Xml;

import org.xmlpull.v1.XmlPullParser;

import java.io.File;
import java.io.FileInputStream;
import java.util.HashMap;
import java.util.Map;

/**
 * 102 兼容：直接解析 SharedPreferences 的 XML 文件。
 *
 * <p>LSPosed 的 libxposed 102 不再提供 XSharedPreferences，这里按原始类的语义实现：
 * 读 {@code /data/data/<pkg>/shared_prefs/<name>.xml}（或构造时传入的文件），
 * 解析成 {@code Map<String, Object>}，再供 {@link android.content.SharedPreferences} 适配层使用。</p>
 */
public class XSharedPreferences {
    private static final String DEFAULT_DIR = "/data/data/io.github.hypertoolspro/shared_prefs/";
    private static final String DEFAULT_NAME = "config";

    private final Map<String, Object> map = new HashMap<>();
    private File file;

    public XSharedPreferences(String packageName, String prefName) {
        this(new File("/data/data/" + packageName + "/shared_prefs/" + prefName + ".xml"));
    }

    public XSharedPreferences(File f) {
        file = f != null ? f : new File(DEFAULT_DIR + DEFAULT_NAME + ".xml");
        reload();
    }

    /** 重新从磁盘读取。文件不存在或读不到时保持空表（调用方走默认值）。 */
    public boolean reload() {
        synchronized (map) {
            map.clear();
            if (file == null || !file.isFile() || !file.canRead()) {
                return false;
            }
            FileInputStream in = null;
            try {
                in = new FileInputStream(file);
                XmlPullParser p = Xml.newPullParser();
                p.setInput(in, "UTF-8");
                String tag = null;
                for (int e = p.getEventType(); e != XmlPullParser.END_DOCUMENT; e = p.next()) {
                    if (e == XmlPullParser.START_TAG) {
                        tag = p.getName();
                        if (!"map".equals(tag)) {
                            String name = p.getAttributeValue(null, "name");
                            String value = p.getAttributeValue(null, "value");
                            if (name != null) {
                                put(tag, name, value);
                            }
                        }
                    }
                }
                return true;
            } catch (Throwable ignored) {
                return false;
            } finally {
                if (in != null) {
                    try {
                        in.close();
                    } catch (Throwable ignored) {
                    }
                }
            }
        }
    }

    private void put(String type, String name, String value) {
        try {
            if ("boolean".equals(type)) {
                map.put(name, Boolean.valueOf("true".equals(value)));
            } else if ("int".equals(type)) {
                map.put(name, Integer.valueOf(value));
            } else if ("long".equals(type)) {
                map.put(name, Long.valueOf(value));
            } else if ("float".equals(type)) {
                map.put(name, Float.valueOf(value));
            } else if ("string".equals(type)) {
                map.put(name, value == null ? "" : value);
            }
        } catch (Throwable ignored) {
        }
    }

    public Map<String, ?> getAll() {
        synchronized (map) {
            return new HashMap<>(map);
        }
    }

    public boolean contains(String k) {
        synchronized (map) {
            return map.containsKey(k);
        }
    }

    public boolean getBoolean(String k, boolean d) {
        Object v;
        synchronized (map) {
            v = map.get(k);
        }
        return v instanceof Boolean ? (Boolean) v : d;
    }

    public int getInt(String k, int d) {
        Object v;
        synchronized (map) {
            v = map.get(k);
        }
        return v instanceof Number ? ((Number) v).intValue() : d;
    }

    public long getLong(String k, long d) {
        Object v;
        synchronized (map) {
            v = map.get(k);
        }
        return v instanceof Number ? ((Number) v).longValue() : d;
    }

    public float getFloat(String k, float d) {
        Object v;
        synchronized (map) {
            v = map.get(k);
        }
        return v instanceof Number ? ((Number) v).floatValue() : d;
    }

    public String getString(String k, String d) {
        Object v;
        synchronized (map) {
            v = map.get(k);
        }
        return v == null ? d : String.valueOf(v);
    }

    public void makeWorldReadable() {
    }
}
