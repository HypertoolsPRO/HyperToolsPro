package com.dsh.pillmaster.auto

import com.dsh.pillmaster.ModuleText

/** 把活动类名里的常见英文词翻译成中文，保留原类名。 */
object ActivityNames {

    private val MAP = mapOf(
        "main" to "主页", "home" to "首页",
        "detail" to "详情", "details" to "详情",
        "splash" to "启动页", "welcome" to "欢迎页", "guide" to "引导页",
        "login" to "登录", "register" to "注册",
        "setting" to "设置", "settings" to "设置",
        "search" to "搜索", "list" to "列表",
        "player" to "播放器", "play" to "播放", "video" to "视频", "vod" to "点播",
        "live" to "直播", "cinema" to "影院", "topic" to "专题", "channel" to "频道",
        "discover" to "发现", "web" to "网页", "webview" to "网页", "browser" to "浏览器",
        "chat" to "聊天", "message" to "消息", "msg" to "消息",
        "profile" to "个人主页", "user" to "用户", "account" to "账号",
        "camera" to "相机", "capture" to "拍照", "scan" to "扫描", "scanner" to "扫描",
        "pay" to "支付", "payment" to "支付", "order" to "订单", "cart" to "购物车",
        "comment" to "评论", "share" to "分享", "edit" to "编辑", "publish" to "发布",
        "preview" to "预览", "gallery" to "相册", "album" to "相册",
        "image" to "图片", "photo" to "图片", "download" to "下载", "upload" to "上传",
        "notification" to "通知", "about" to "关于", "help" to "帮助", "feedback" to "反馈",
        "record" to "录制", "task" to "任务", "dialog" to "弹窗", "popup" to "弹窗",
        "permission" to "权限", "ad" to "广告", "advert" to "广告", "mall" to "商城",
        "shop" to "商店", "game" to "游戏", "music" to "音乐", "book" to "书籍",
        "reader" to "阅读", "novel" to "小说", "comic" to "漫画", "sport" to "运动",
        "news" to "新闻", "feed" to "信息流", "publish" to "发布", "draft" to "草稿",
        "select" to "选择", "picker" to "选择器", "crop" to "裁剪", "filter" to "滤镜"
    )

    private val SKIP = setOf(
        "activity", "ui", "page", "fragment", "impl", "v2", "v3", "base", "common",
        "container", "host", "entry", "screen", "view"
    )

    fun cn(simple: String): String {
        val parts = ArrayList<String>()
        for (token in split(simple)) {
            if (token.isEmpty()) continue
            val key = token.lowercase()
            if (key in SKIP) continue
            val cn = MAP[key] ?: continue
            val localized = ModuleText.tr(cn)
            if (!parts.contains(localized)) parts.add(localized)
        }
        return parts.joinToString(" · ")
    }

    fun label(simple: String): String {
        val cn = cn(simple)
        return if (cn.isEmpty()) simple else "$cn  $simple"
    }

    private fun split(s: String): List<String> {
        val out = ArrayList<String>()
        val sb = StringBuilder()
        var prevUpper = true
        for (ch in s) {
            if (ch == '_' || ch == '$') {
                if (sb.isNotEmpty()) { out.add(sb.toString()); sb.setLength(0) }
                prevUpper = true
                continue
            }
            if (ch.isUpperCase() && !prevUpper && sb.isNotEmpty()) {
                out.add(sb.toString())
                sb.setLength(0)
            }
            sb.append(ch)
            prevUpper = ch.isUpperCase() || ch.isDigit()
        }
        if (sb.isNotEmpty()) out.add(sb.toString())
        return out
    }
}
