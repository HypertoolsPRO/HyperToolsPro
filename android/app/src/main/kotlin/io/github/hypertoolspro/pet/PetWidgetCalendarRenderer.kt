package io.github.hypertoolspro.pet

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.icu.util.Calendar as IcuCalendar
import android.icu.util.ChineseCalendar
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.floor

/**
 * Draws the Xiaomi-style calendar strip as one bitmap. Keeping it a single
 * RemoteViews child avoids 20+ extra TextViews in the home widget while still
 * allowing the current day to be highlighted.
 */
internal object PetWidgetCalendarRenderer {
    private const val WIDTH = 420
    private const val HEIGHT = 192
    private const val SCALE = 3f

    private const val COLOR_YEAR = 0xFFD6DFEA.toInt()
    private const val COLOR_LABEL = 0xFFA9B8CA.toInt()
    private const val COLOR_WEEKDAY = 0xFF9FAFC4.toInt()
    private const val COLOR_DATE = 0xFFC9D4E2.toInt()
    private const val COLOR_TODAY = 0xFFFFFFFF.toInt()
    private const val COLOR_TODAY_BG = 0xFF4C78C2.toInt()

    private val chineseWeekdays = listOf("一", "二", "三", "四", "五", "六", "日")
    private val chineseMonths = listOf(
        "正月", "二月", "三月", "四月", "五月", "六月",
        "七月", "八月", "九月", "十月", "冬月", "腊月",
    )
    private val chineseDays = listOf(
        "初一", "初二", "初三", "初四", "初五", "初六", "初七", "初八", "初九", "初十",
        "十一", "十二", "十三", "十四", "十五", "十六", "十七", "十八", "十九", "二十",
        "廿一", "廿二", "廿三", "廿四", "廿五", "廿六", "廿七", "廿八", "廿九", "三十",
    )

    private data class SolarTerm(val month: Int, val name: String, val c: Double)

    private val solarTerms = listOf(
        SolarTerm(1, "小寒", 6.11), SolarTerm(1, "大寒", 20.84),
        SolarTerm(2, "立春", 4.6295), SolarTerm(2, "雨水", 19.4599),
        SolarTerm(3, "惊蛰", 6.3826), SolarTerm(3, "春分", 21.4155),
        SolarTerm(4, "清明", 5.59), SolarTerm(4, "谷雨", 20.888),
        SolarTerm(5, "立夏", 6.318), SolarTerm(5, "小满", 21.86),
        SolarTerm(6, "芒种", 6.5), SolarTerm(6, "夏至", 22.2),
        SolarTerm(7, "小暑", 7.928), SolarTerm(7, "大暑", 23.65),
        SolarTerm(8, "立秋", 8.35), SolarTerm(8, "处暑", 23.95),
        SolarTerm(9, "白露", 8.44), SolarTerm(9, "秋分", 23.822),
        SolarTerm(10, "寒露", 9.098), SolarTerm(10, "霜降", 24.218),
        SolarTerm(11, "立冬", 8.218), SolarTerm(11, "小雪", 23.08),
        SolarTerm(12, "大雪", 7.9), SolarTerm(12, "冬至", 22.6),
    )

    private data class CachedCalendar(val key: String, val bitmap: Bitmap)
    private data class CachedDescription(val key: String, val text: String)

    @Volatile
    private var cached: CachedCalendar? = null

    @Volatile
    private var cachedDescription: CachedDescription? = null

    @Synchronized
    fun clear() {
        cached = null
        cachedDescription = null
    }

    @Suppress("DEPRECATION")
    @Synchronized
    fun get(): Bitmap? {
        val today = LocalDate.now()
        val locale = Locale.getDefault()
        val key = "${today.toEpochDay()}:${locale.toLanguageTag()}"
        cached?.takeIf { it.key == key }?.let { return it.bitmap }
        val bitmap = runCatching { render(today, locale) }.getOrNull() ?: return null
        cached = CachedCalendar(key, bitmap)
        return bitmap
    }

    fun description(): String {
        val today = LocalDate.now()
        val locale = Locale.getDefault()
        val key = "${today.toEpochDay()}:${locale.toLanguageTag()}"
        cachedDescription?.takeIf { it.key == key }?.let { return it.text }
        val view = weekView(today, locale)
        val range = "${view.week.first().monthValue}/${view.week.first().dayOfMonth} - " +
            "${view.week.last().monthValue}/${view.week.last().dayOfMonth}"
        val text = buildList {
            add(view.yearMonth)
            add(range)
            add("今天 ${view.today.monthValue}/${view.today.dayOfMonth}")
            if (view.label.isNotBlank()) add(view.label)
        }.joinToString(" · ")
        cachedDescription = CachedDescription(key, text)
        return text
    }

    private data class WeekView(
        val yearMonth: String,
        val week: List<LocalDate>,
        val today: LocalDate,
        val weekdayLabels: List<String>,
        val label: String,
    )

    private fun weekView(today: LocalDate, locale: Locale): WeekView {
        val start = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val week = (0L..6L).map { start.plusDays(it) }
        val labels = if (locale.language == "zh") {
            chineseWeekdays
        } else {
            val formatter = DateTimeFormatter.ofPattern("EEEEE", locale)
            week.map { it.format(formatter) }
        }
        val chinese = locale.language == "zh"
        val label = if (chinese) {
            solarTerm(today) ?: lunarLabel(today)
        } else {
            ""
        }
        return WeekView(
            yearMonth = today.format(DateTimeFormatter.ofPattern("yyyy/MM", Locale.ROOT)),
            week = week,
            today = today,
            weekdayLabels = labels,
            label = label,
        )
    }

    @Suppress("DEPRECATION")
    private fun render(today: LocalDate, locale: Locale): Bitmap {
        val view = weekView(today, locale)
        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_4444)
        val canvas = Canvas(bitmap)
        val scale = SCALE

        fun px(dp: Float): Float = dp * scale

        val regular = Typeface.create("sans-serif", Typeface.NORMAL)
        val medium = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { isSubpixelText = true }

        paint.typeface = medium
        paint.textSize = px(11f)
        paint.color = COLOR_YEAR
        paint.textAlign = Paint.Align.LEFT
        canvas.drawText(view.yearMonth, px(8f), px(18f), paint)

        if (view.label.isNotBlank()) {
            paint.typeface = regular
            paint.textSize = px(8.5f)
            paint.color = COLOR_LABEL
            paint.textAlign = Paint.Align.RIGHT
            canvas.drawText(view.label, px(WIDTH / SCALE - 8f), px(18f), paint)
        }

        val contentWidth = 140f - 16f
        val columnWidth = contentWidth / 7f
        val labelPaint = Paint(paint).apply {
            typeface = regular
            textSize = px(8.5f)
            color = COLOR_WEEKDAY
            textAlign = Paint.Align.CENTER
        }
        for (index in view.week.indices) {
            val centerX = px(8f + columnWidth * (index + 0.5f))
            canvas.drawText(view.weekdayLabels.getOrElse(index) { "" }, centerX, px(33f), labelPaint)
        }

        val todayIndex = view.week.indexOf(today)
        if (todayIndex >= 0) {
            val centerX = px(8f + columnWidth * (todayIndex + 0.5f))
            paint.color = COLOR_TODAY_BG
            paint.style = Paint.Style.FILL
            canvas.drawRoundRect(
                RectF(centerX - px(9f), px(37f), centerX + px(9f), px(60f)),
                px(6f),
                px(6f),
                paint,
            )
        }

        val datePaint = Paint(paint).apply {
            typeface = medium
            textSize = px(12f)
            textAlign = Paint.Align.CENTER
        }
        for (index in view.week.indices) {
            val centerX = px(8f + columnWidth * (index + 0.5f))
            datePaint.color = if (index == todayIndex) COLOR_TODAY else COLOR_DATE
            canvas.drawText(view.week[index].dayOfMonth.toString(), centerX, px(54f), datePaint)
        }
        return bitmap
    }

    private fun solarTerm(date: LocalDate): String? {
        if (date.year !in 2000..2099) return null
        val y = date.year % 100
        val cOffset = ((y - 1) / 4.0).let(::floor).toInt()
        return solarTerms.firstOrNull { term ->
            if (term.month != date.monthValue) return@firstOrNull false
            val day = floor(y * 0.2422 + term.c).toInt() - cOffset
            day == date.dayOfMonth
        }?.name
    }

    private fun lunarLabel(today: LocalDate): String = runCatching {
        val chinese = ChineseCalendar()
        chinese.timeInMillis = today.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val month = chinese.get(IcuCalendar.MONTH) + 1
        val day = chinese.get(IcuCalendar.DAY_OF_MONTH)
        val leap = chinese.get(IcuCalendar.IS_LEAP_MONTH) == 1
        val monthName = chineseMonths.getOrNull(month - 1) ?: "月"
        val dayName = chineseDays.getOrNull(day - 1) ?: day.toString()
        (if (leap) "闰" else "") + monthName + dayName
    }.getOrDefault("")
}
