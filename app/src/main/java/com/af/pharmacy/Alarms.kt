package com.af.pharmacy

import android.app.*
import android.content.*
import android.media.*
import org.json.*
import java.util.Calendar

data class Med(val id: Int, val name: String, val times: List<Int>, val rel: Int, val pre: Int, val post: Int)

fun prefs(c: Context): SharedPreferences = c.getSharedPreferences("af", Context.MODE_PRIVATE)

fun loadMeds(c: Context): MutableList<Med> {
    val a = JSONArray(prefs(c).getString("meds", "[]"))
    return MutableList(a.length()) { i ->
        val o = a.getJSONObject(i)
        val t = o.getJSONArray("times")
        Med(o.getInt("id"), o.getString("name"), List(t.length()) { t.getInt(it) }, o.getInt("rel"), o.getInt("pre"), o.getInt("post"))
    }
}

fun saveMeds(c: Context, meds: List<Med>) {
    val a = JSONArray()
    meds.forEach { m ->
        a.put(JSONObject().put("id", m.id).put("name", m.name).put("times", JSONArray(m.times))
            .put("rel", m.rel).put("pre", m.pre).put("post", m.post))
    }
    prefs(c).edit().putString("meds", a.toString()).apply()
}

/** minute of day to message. rel: 0 none, 1 before food, 2 with, 3 after */
fun events(m: Med): List<Pair<Int, String>> = m.times.flatMap { t ->
    val list = mutableListOf<Pair<Int, String>>()
    fun add(offset: Int, text: String) { list.add(Math.floorMod(t + offset, 1440) to text) }
    if (m.pre > 0) add(-m.pre, "من دلوقتي متاكلش، ميعاد ${m.name} بعد ${m.pre} دقيقة")
    if (m.rel == 3) add(-(m.pre + 15), "كل دلوقتي، ${m.name} بيتاخد بعد الأكل")
    val food = listOf("", " (قبل الأكل)", " (في نص الأكل)", " (بعد الأكل)")[m.rel]
    val wait = if (m.post > 0) "، ومتاكلش لمدة ${m.post} دقيقة" else ""
    add(0, "خد دوا ${m.name}$food$wait")
    if (m.post > 0) add(m.post, "تقدر تاكل دلوقتي بعد ${m.name}")
    list
}

private fun pending(c: Context, code: Int, minute: Int, text: String): PendingIntent =
    PendingIntent.getBroadcast(c, code,
        Intent(c, AlarmReceiver::class.java).putExtra("code", code).putExtra("minute", minute).putExtra("text", text),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

fun schedule(c: Context, code: Int, minute: Int, text: String) {
    val at = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, minute / 60); set(Calendar.MINUTE, minute % 60)
        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
    }.timeInMillis
    val am = c.getSystemService(AlarmManager::class.java)
    val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
    try { am.setAlarmClock(AlarmManager.AlarmClockInfo(at, open), pending(c, code, minute, text)) }
    catch (e: SecurityException) { am.set(AlarmManager.RTC_WAKEUP, at, pending(c, code, minute, text)) }
}

fun scheduleMed(c: Context, m: Med) = events(m).forEachIndexed { i, e -> schedule(c, m.id * 1000 + i, e.first, e.second) }
fun cancelMed(c: Context, m: Med) = events(m).forEachIndexed { i, e ->
    c.getSystemService(AlarmManager::class.java).cancel(pending(c, m.id * 1000 + i, e.first, e.second))
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val code = i.getIntExtra("code", 0)
        val text = i.getStringExtra("text") ?: return
        val nm = c.getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel("doses", "مواعيد الأدوية", NotificationManager.IMPORTANCE_HIGH)
        channel.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
        channel.enableVibration(true)
        nm.createNotificationChannel(channel)
        nm.notify(code, Notification.Builder(c, "doses").setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("صيدليتك").setContentText(text).setStyle(Notification.BigTextStyle().bigText(text))
            .setAutoCancel(true).build())
        schedule(c, code, i.getIntExtra("minute", 0), text)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) = loadMeds(c).forEach { scheduleMed(c, it) }
}
