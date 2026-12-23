package com.af.pharmacy

import android.app.*
import android.content.*
import android.media.*
import org.json.*
import java.util.Calendar

data class Med(val id: Int, val name: String, val times: List<Int>, val rel: Int, val pre: Int, val post: Int)
data class Event(val minute: Int, val text: String, val dose: Boolean)
const val RETRY = 100_000_000
const val TEN = 600_000L

fun prefs(c: Context): SharedPreferences = c.getSharedPreferences("af", Context.MODE_PRIVATE)

fun loadMeds(c: Context): List<Med> {
    val a = JSONArray(prefs(c).getString("meds", "[]"))
    return List(a.length()) { i ->
        val o = a.getJSONObject(i)
        val t = o.getJSONArray("times")
        Med(o.getInt("id"), o.getString("name"), List(t.length()) { t.getInt(it) }, o.getInt("rel"), o.getInt("pre"), o.getInt("post"))
    }
}

fun saveMeds(c: Context, meds: List<Med>) {
    val a = JSONArray()
    meds.forEach {
        a.put(JSONObject().put("id", it.id).put("name", it.name).put("times", JSONArray(it.times))
            .put("rel", it.rel).put("pre", it.pre).put("post", it.post))
    }
    prefs(c).edit().putString("meds", a.toString()).apply()
}

fun addLog(c: Context, name: String, taken: Boolean) {
    val old = JSONArray(prefs(c).getString("log", "[]"))
    val a = JSONArray().put(JSONObject().put("at", System.currentTimeMillis()).put("name", name).put("ok", taken))
    for (i in 0 until minOf(old.length(), 299)) a.put(old.get(i))
    prefs(c).edit().putString("log", a.toString()).apply()
}

fun events(m: Med): List<Event> = m.times.flatMap { t ->
    val list = mutableListOf<Event>()
    fun add(offset: Int, text: String, dose: Boolean = false) { list.add(Event(Math.floorMod(t + offset, 1440), text, dose)) }
    if (m.pre > 0) add(-m.pre, "من دلوقتي متاكلش، ميعاد ${m.name} بعد ${m.pre} دقيقة")
    if (m.rel == 3) add(-(m.pre + 15), "كل دلوقتي، ${m.name} بيتاخد بعد الأكل")
    val food = listOf("", " (قبل الأكل)", " (في نص الأكل)", " (بعد الأكل)")[m.rel]
    add(0, "خد دوا ${m.name}$food" + if (m.post > 0) "، ومتاكلش لمدة ${m.post} دقيقة" else "", true)
    if (m.post > 0) add(m.post, "تقدر تاكل دلوقتي بعد ${m.name}")
    list
}

fun alarm(c: Context, m: Med, code: Int, text: String, dose: Boolean): Intent =
    Intent(c, AlarmReceiver::class.java).putExtra("code", code).putExtra("name", m.name)
        .putExtra("text", text).putExtra("dose", dose)

private fun pending(c: Context, request: Int, i: Intent) =
    PendingIntent.getBroadcast(c, request, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

fun setAt(c: Context, request: Int, at: Long, i: Intent) {
    val am = c.getSystemService(AlarmManager::class.java)
    val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
    try { am.setAlarmClock(AlarmManager.AlarmClockInfo(at, open), pending(c, request, i)) }
    catch (e: SecurityException) { am.set(AlarmManager.RTC_WAKEUP, at, pending(c, request, i)) }
}

fun nextTime(minute: Int): Long = Calendar.getInstance().apply {
    set(Calendar.HOUR_OF_DAY, minute / 60); set(Calendar.MINUTE, minute % 60)
    set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
}.timeInMillis

fun scheduleMed(c: Context, m: Med) = events(m).forEachIndexed { i, e ->
    val code = m.id * 1000 + i
    setAt(c, code, nextTime(e.minute), alarm(c, m, code, e.text, e.dose).putExtra("daily", e.minute))
}

/** stop ringing and retries for one notification code */
fun stop(c: Context, code: Int) {
    c.getSystemService(NotificationManager::class.java).cancel(code)
    c.getSystemService(AlarmManager::class.java).cancel(pending(c, code + RETRY, Intent(c, AlarmReceiver::class.java)))
}

fun codes(m: Med) = events(m).indices.map { m.id * 1000 + it } + listOf(m.id * 1000 + 900, m.id * 1000 + 901)

fun cancelMed(c: Context, m: Med) = codes(m).forEach {
    stop(c, it)
    c.getSystemService(AlarmManager::class.java).cancel(pending(c, it, Intent(c, AlarmReceiver::class.java)))
}

fun ring(c: Context, i: Intent) {
    val code = i.getIntExtra("code", 0)
    val dose = i.getBooleanExtra("dose", false)
    val text = i.getStringExtra("text") ?: return
    val nm = c.getSystemService(NotificationManager::class.java)
    val id = if (dose) "alarm2" else "info"
    val channel = NotificationChannel(id, if (dose) "منبه الجرعات" else "تنبيهات الأكل", NotificationManager.IMPORTANCE_HIGH)
    if (dose) {
        channel.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
        channel.enableVibration(true)
    }
    nm.createNotificationChannel(channel)
    val b = Notification.Builder(c, id).setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
        .setContentTitle("صيدليتك").setContentText(text).setStyle(Notification.BigTextStyle().bigText(text))
        .setContentIntent(PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
    if (dose) listOf("taken" to "أخدته", "snooze" to "كمان ١٠ دقايق").forEach { (action, label) ->
        b.addAction(Notification.Action.Builder(null, label, pending(c, code, Intent(i).setAction(action))).build())
    }
    val n = b.build()
    if (dose) n.flags = n.flags or Notification.FLAG_INSISTENT
    nm.notify(code, n)
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val code = i.getIntExtra("code", 0)
        val name = i.getStringExtra("name") ?: return
        val again = Intent(i).setAction(null).putExtra("daily", -1)
        when (i.action) {
            "taken" -> { stop(c, code); addLog(c, name, true) }
            "snooze" -> { stop(c, code); setAt(c, code + RETRY, System.currentTimeMillis() + TEN, again.putExtra("n", 0)) }
            else -> {
                ring(c, i)
                val daily = i.getIntExtra("daily", -1)
                if (daily >= 0) setAt(c, code, nextTime(daily), Intent(i))
                if (i.getBooleanExtra("dose", false)) {
                    val n = i.getIntExtra("n", 0)
                    if (n < 2) setAt(c, code + RETRY, System.currentTimeMillis() + TEN, again.putExtra("n", n + 1))
                    else addLog(c, name, false)
                }
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) = loadMeds(c).forEach { scheduleMed(c, it) }
}
