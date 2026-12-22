package io.github.hypertoolspro.pet

import android.icu.util.Calendar as IcuCalendar
import android.icu.util.ChineseCalendar
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.floor

/** Localized labels for the widget's native calendar row. */
internal data class PetWidgetCalendarContent(
    val yearMonth: String,
    val weekdayLabels: List<String>,
    val dayNumbers: List<String>,
    val todayIndex: Int,
    val label: String,
    val description: String,
)

/**
 * Supplies the calendar text for the widget. The card is built from real
 * TextViews so its letterforms keep their proportions while the widget width
 * changes; a scaled bitmap stretched the glyphs at 3x2.
 */
internal object PetWidgetCalendarRenderer {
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

    private data class WeekView(
        val yearMonth: String,
        val week: List<LocalDate>,
        val today: LocalDate,
        val weekdayLabels: List<String>,
        val label: String,
    )

    private data class CachedContent(val key: String, val content: PetWidgetCalendarContent)

    @Volatile
    private var cached: CachedContent? = null

    @Synchronized
    fun clear() {
        cached = null
    }

    @Synchronized
    fun content(): PetWidgetCalendarContent {
        val today = LocalDate.now()
        val locale = Locale.getDefault()
        val key = "${today.toEpochDay()}:${locale.toLanguageTag()}"
        cached?.takeIf { it.key == key }?.let { return it.content }
        val view = weekView(today, locale)
        val range = "${view.week.first().monthValue}/${view.week.first().dayOfMonth} - " +
            "${view.week.last().monthValue}/${view.week.last().dayOfMonth}"
        val description = buildList {
            add(view.yearMonth)
            add(range)
            add("今天 ${view.today.monthValue}/${view.today.dayOfMonth}")
            if (view.label.isNotBlank()) add(view.label)
        }.joinToString(" · ")
        val content = PetWidgetCalendarContent(
            yearMonth = view.yearMonth,
            weekdayLabels = view.weekdayLabels,
            dayNumbers = view.week.map { it.dayOfMonth.toString() },
            todayIndex = view.week.indexOf(view.today),
            label = view.label,
            description = description,
        )
        cached = CachedContent(key, content)
        return content
    }

    fun description(): String = content().description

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
