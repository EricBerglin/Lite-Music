package com.eric.changheng.ui.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import com.eric.changheng.model.AmbientSoundItem
import com.eric.changheng.model.AmbientSoundSource
import com.eric.changheng.model.AppLang
import com.eric.changheng.model.AppSkin
import com.eric.changheng.model.AppTab
import com.eric.changheng.model.MeSubTab
import com.eric.changheng.model.PlanSubTab
import com.eric.changheng.model.RoutineKind
import com.eric.changheng.model.SportMode
import com.eric.changheng.model.TaskBucket
import com.eric.changheng.model.ThemeMode
import com.eric.changheng.model.TimerMode
import java.util.Locale

val LocalIsEnglish = compositionLocalOf { false }

fun resolveIsEnglish(lang: AppLang): Boolean = when (lang) {
  AppLang.EN -> true
  AppLang.ZH -> false
  AppLang.SYSTEM -> !Locale.getDefault().language.startsWith("zh", ignoreCase = true)
}

@Composable
fun tr(zh: String, en: String): String = if (LocalIsEnglish.current) en else zh

@Composable
fun AppTab.displayLabel(): String = when (this) {
  AppTab.NOW -> tr("此刻", "Now")
  AppTab.PLAN -> tr("计划", "Plan")
  AppTab.WELLNESS -> tr("身心", "Wellness")
  AppTab.ME -> tr("我的", "Me")
}

@Composable
fun PlanSubTab.displayLabel(): String = when (this) {
  PlanSubTab.TASKS -> tr("任务", "Tasks")
  PlanSubTab.ROUTINE -> tr("作息与日历", "Routine")
}

@Composable
fun MeSubTab.displayLabel(): String = when (this) {
  MeSubTab.STATS -> tr("我的数据", "My Data")
  MeSubTab.SETTINGS -> tr("偏好设置", "Settings")
}

@Composable
fun TimerMode.displayLabel(): String = when (this) {
  TimerMode.FOCUS -> tr("专注", "Focus")
  TimerMode.SHORT_BREAK -> tr("短休息", "Short Break")
  TimerMode.LONG_BREAK -> tr("长休息", "Long Break")
}

@Composable
fun SportMode.displayLabel(): String = when (this) {
  SportMode.STOPWATCH -> tr("正计时", "Stopwatch")
  SportMode.COUNTDOWN -> tr("倒计时", "Countdown")
  SportMode.INTERVAL -> tr("间歇", "Interval")
}

@Composable
fun TaskBucket.displayLabel(): String = when (this) {
  TaskBucket.TODAY -> tr("今天", "Today")
  TaskBucket.TOMORROW -> tr("明天", "Tomorrow")
  TaskBucket.DAILY -> tr("每天重复", "Daily")
}

@Composable
fun RoutineKind.displayLabel(): String = when (this) {
  RoutineKind.NORMAL -> tr("普通", "Normal")
  RoutineKind.FOCUS -> tr("专注", "Focus")
  RoutineKind.SPORT -> tr("运动", "Workout")
}

@Composable
fun AppSkin.displayLabel(): String = when (this) {
  AppSkin.DEFAULT -> tr("默认", "Default")
  AppSkin.TIDE -> tr("潮汐静谧", "Tide")
  AppSkin.TAC -> tr("战术终端", "Tactical")
  AppSkin.STAR -> tr("星旅", "Astral")
  AppSkin.JADE -> tr("墨玉禅意", "Ink Jade")
}

@Composable
fun ThemeMode.displayLabel(): String = when (this) {
  ThemeMode.DARK -> tr("深色", "Dark")
  ThemeMode.LIGHT -> tr("浅色", "Light")
  ThemeMode.SYSTEM -> tr("跟随系统", "System")
}

@Composable
fun AppLang.displayLabel(): String = when (this) {
  AppLang.ZH -> "中文"
  AppLang.EN -> "English"
  AppLang.SYSTEM -> tr("跟随系统", "System")
}

@Composable
fun AmbientSoundSource.displayBadge(): String = when (this) {
  AmbientSoundSource.RECORDING -> tr("实录", "Recording")
  AmbientSoundSource.SYNTH -> tr("合成音景", "Synth")
  AmbientSoundSource.GENERATED -> tr("内置生成", "Generated")
  AmbientSoundSource.IMPORTED -> tr("本机导入", "Imported")
}

@Composable
fun AmbientSoundItem.displayName(): String {
  return if (LocalIsEnglish.current && nameEn.isNotBlank()) nameEn else name
}

@Composable
fun categoryDisplayName(cat: String): String = if (!LocalIsEnglish.current) cat else when (cat) {
  "全部" -> "All"
  "雨声" -> "Rain"
  "水流" -> "Water"
  "风与自然" -> "Nature"
  "动物" -> "Animals"
  "室内" -> "Indoor"
  "城市交通" -> "City"
  "生活声音" -> "Daily"
  "我的音频" -> "My Audio"
  else -> cat
}

@Composable
fun sportTypeDisplayName(type: String): String = sportTypeLabel(type, LocalIsEnglish.current)

fun sportTypeLabel(type: String, isEn: Boolean): String = if (!isEn) type else when (type) {
  "跑步" -> "Run"
  "HIIT" -> "HIIT"
  "力量" -> "Strength"
  "平板支撑" -> "Plank"
  "跳绳" -> "Jump Rope"
  "拉伸" -> "Stretch"
  "骑行" -> "Cycling"
  "其他" -> "Other"
  else -> type
}

fun timerModeLabel(mode: TimerMode, isEn: Boolean): String = when (mode) {
  TimerMode.FOCUS -> if (isEn) "Focus" else "专注"
  TimerMode.SHORT_BREAK -> if (isEn) "Short Break" else "短休息"
  TimerMode.LONG_BREAK -> if (isEn) "Long Break" else "长休息"
}

fun sportModeLabel(mode: SportMode, isEn: Boolean): String = when (mode) {
  SportMode.STOPWATCH -> if (isEn) "Stopwatch" else "正计时"
  SportMode.COUNTDOWN -> if (isEn) "Countdown" else "倒计时"
  SportMode.INTERVAL -> if (isEn) "Interval" else "间歇"
}

@Composable
fun defaultTagDisplayName(tag: String): String = defaultTagLabel(tag, LocalIsEnglish.current)

fun defaultTagLabel(tag: String, isEn: Boolean): String = if (!isEn) tag else when (tag) {
  "英语" -> "English"
  "专升本" -> "Exam Prep"
  "AI 学习" -> "AI Study"
  "阅读" -> "Reading"
  else -> tag
}

@Composable
fun defaultRoutineDisplayName(name: String): String = defaultRoutineLabel(name, LocalIsEnglish.current)

fun defaultRoutineLabel(name: String, isEn: Boolean): String = if (!isEn) name else when (name) {
  "起床" -> "Wake Up"
  "早餐" -> "Breakfast"
  "上午专注" -> "Morning Focus"
  "午休" -> "Midday Nap"
  "运动时间" -> "Workout Time"
  "睡觉" -> "Bedtime"
  else -> name
}
