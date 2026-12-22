package com.dsh.pillmaster;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 远程公告：读 QQ 收藏分享页 note-content 里的整段正文（含换行与图片地址）。
 *
 * 页面是服务端直出 HTML，所以直接 GET 再按 div 配对解析，不依赖 WebView。
 * 网络失败、页面改版时返回 null，调用方静默处理。
 */
final class Remote {

    static final String NOTICE_URL =
            "https://sharechain.qq.com/5a28125ffb3930a8affb45a1e0938731?qq_aio_chat_type=2";

    private static final Pattern BRACKET = Pattern.compile("【([^】]{1,4000})】");

    /** 最近一次抓取到的图片地址（按正文出现顺序）。 */
    private static final List<String> IMAGES = new ArrayList<String>();

    /** 公告正文 + 图片。 */
    static final class Page {
        String text;
        final List<String> images = new ArrayList<String>();
    }

    /** 有长【】正文就取中间，否则整段（短标题如【Q群:xxx】不截断）。 */
    static String pick(String raw) {
        if (raw == null) {
            return null;
        }
        Matcher b = BRACKET.matcher(raw);
        if (b.find()) {
            String inner = b.group(1).trim();
            if (inner.length() >= 60) {
                return inner;
            }
        }
        return raw.trim();
    }

    private Remote() {
    }

    static Page fetchPage() {
        IMAGES.clear();
        Page p = new Page();
        p.text = fetchNoteText();
        p.images.addAll(IMAGES);
        return p;
    }

    /** 下载公告图片（带 referer，QQ 图床需要）。 */
    static byte[] fetchImage(String url) {
        HttpURLConnection c = null;
        try {
            String u = url.startsWith("//") ? "https:" + url : url;
            c = (HttpURLConnection) new URL(u).openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            c.setRequestProperty("User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 "
                            + "(KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36");
            c.setRequestProperty("Referer", "https://sharechain.qq.com/");
            if (c.getResponseCode() != 200) {
                return null;
            }
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            java.io.InputStream in = c.getInputStream();
            try {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    if (out.size() > 8 * 1024 * 1024) break;
                }
            } finally {
                in.close();
            }
            return out.toByteArray();
        } catch (Throwable t) {
            return null;
        } finally {
            if (c != null) {
                c.disconnect();
            }
        }
    }

    static String fetchNoteText() {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(NOTICE_URL).openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            c.setInstanceFollowRedirects(true);
            c.setRequestProperty("User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 "
                            + "(KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36");
            c.setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9");
            if (c.getResponseCode() != 200) {
                return null;
            }
            StringBuilder sb = new StringBuilder();
            BufferedReader r = new BufferedReader(
                    new InputStreamReader(c.getInputStream(), "UTF-8"));
            try {
                String line;
                while ((line = r.readLine()) != null) {
                    sb.append(line).append('\n');
                    if (sb.length() > 256 * 1024) {
                        break;
                    }
                }
            } finally {
                r.close();
            }

            String text = extractNote(sb.toString());
            if (text == null) {
                return null;
            }
            text = text.replace("&nbsp;", " ")
                    .replace("&amp;", "&")
                    .replace("&lt;", "<")
                    .replace("&gt;", ">")
                    .replace("&quot;", "\"")
                    .replace("&#39;", "'")
                    .trim();
            // 分享页会把真实换行折叠成空格：允许作者用字面量 \n 或（\n）标记换行
            text = text.replace("（\\n）", "\n")
                    .replace("(\\n)", "\n")
                    .replace("\\n", "\n");
            return text.trim();
        } catch (Throwable t) {
            return null;
        } finally {
            if (c != null) {
                c.disconnect();
            }
        }
    }

    /** 取 class="note-content" 的整段（内部还有嵌套 div，不能只用非贪婪正则）。 */
    private static String extractNote(String html) {
        int marker = html.indexOf("<div class=\"note-content\"");
        if (marker < 0) {
            return null;
        }
        int start = html.lastIndexOf("<div", marker);
        if (start < 0) {
            return null;
        }
        Pattern tag = Pattern.compile("<div\\b[^>]*>|</div>", Pattern.CASE_INSENSITIVE);
        Matcher m = tag.matcher(html);
        m.region(start, html.length());
        int depth = 0;
        int end = -1;
        while (m.find()) {
            if (m.group().toLowerCase().startsWith("</")) {
                depth--;
                if (depth == 0) {
                    end = m.end();
                    break;
                }
            } else {
                depth++;
            }
        }
        if (end < 0) {
            return null;
        }
        String body = html.substring(start, end);

        // 收集图片：data-src 优先（懒加载），其次 src
        Matcher im = Pattern.compile("<img[^>]*>", Pattern.CASE_INSENSITIVE).matcher(body);
        while (im.find()) {
            String t = im.group();
            String src = attr(t, "data-src");
            if (src == null || src.isEmpty()) src = attr(t, "src");
            if (src != null && !src.isEmpty()) {
                IMAGES.add(src);
            }
        }

        // div 边界当换行，其余标签去掉（图片不保留占位）
        String text = body.replaceAll("(?is)<div\\b[^>]*>|</div>", "\n")
                .replaceAll("(?is)<br\\s*/?>", "\n")
                .replaceAll("(?is)<img[^>]*>", "")
                .replaceAll("(?is)<[^>]+>", "");
        StringBuilder out = new StringBuilder();
        for (String line : text.split("\n")) {
            String s = line.trim();
            if (!s.isEmpty()) {
                out.append(s).append('\n');
            }
        }
        return out.toString().trim();
    }

    private static String attr(String tag, String name) {
        Matcher m = Pattern.compile(name + "\\s*=\\s*[\"']([^\"']+)[\"']",
                Pattern.CASE_INSENSITIVE).matcher(tag);
        return m.find() ? m.group(1) : null;
    }
}
