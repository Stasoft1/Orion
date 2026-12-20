package app.golos.assistant

import android.Manifest
import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.telecom.TelecomManager
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import androidx.core.content.ContextCompat
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Реальное выполнение голосовых команд на устройстве:
 * «открой приложение …», «позвони …», «напиши смс …»,
 * «поставь будильник …», «включи фонарик», «найди …» и т.д.
 */
object DeviceActions {

    sealed class Outcome {
        data class Done(val response: String, val label: String, val confidence: Int = 97) : Outcome()
        data class NeedPermissions(val permissions: List<String>) : Outcome()
        data class Failed(val response: String) : Outcome()
    }

    @Volatile
    private var torchEnabled = false

    fun execute(context: Context, rawText: String, allowPermissionRequest: Boolean = true): Outcome? {
        val t = rawText.lowercase(Locale("ru")).replace('ё', 'е').trim().trimEnd('.', '!', '?').trim()
        if (t.isEmpty()) return null

        timeAndBattery(context, t)?.let { return it }
        flashlight(context, t)?.let { return it }
        volume(context, t)?.let { return it }
        alarm(context, t)?.let { return it }
        timer(context, t)?.let { return it }
        call(context, t, allowPermissionRequest)?.let { return it }
        sms(context, t, allowPermissionRequest)?.let { return it }
        boundSlot(context, t)?.let { return it }
        webSearch(context, t)?.let { return it }
        openSite(context, t)?.let { return it }
        openApp(context, t)?.let { return it }
        return null
    }

    // ---------- Время / дата / батарея ----------

    private fun timeAndBattery(context: Context, t: String): Outcome? {
        if (Regex("который час|сколько времени|текущее время|сколько сейчас времени").containsMatchIn(t)) {
            val now = SimpleDateFormat("HH:mm", Locale("ru")).format(Date())
            return Outcome.Done("Сейчас $now.", "Время")
        }
        if (Regex("какое сегодня число|какая сегодня дата|какой сегодня день|какое число").containsMatchIn(t)) {
            val now = SimpleDateFormat("EEEE, d MMMM yyyy года", Locale("ru")).format(Date())
            return Outcome.Done("Сегодня $now.", "Дата")
        }
        if (Regex("заряд батареи|сколько заряда|уровень батареи|заряд телефона").containsMatchIn(t)) {
            val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
                ?: return Outcome.Failed("Не удалось прочитать заряд батареи.")
            val level = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            return Outcome.Done("Заряд батареи: $level%.", "Батарея")
        }
        return null
    }

    // ---------- Фонарик ----------

    private fun flashlight(context: Context, t: String): Outcome? {
        if (!t.contains("фонар")) return null
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            ?: return Outcome.Failed("Фонарик недоступен на этом устройстве.")
        val cameraId = try {
            cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        } catch (_: Exception) {
            null
        } ?: return Outcome.Failed("На этом устройстве нет вспышки.")

        val turnOn = when {
            Regex("выключи|потуши|погаси|отключи").containsMatchIn(t) -> false
            Regex("включи|зажги|включить").containsMatchIn(t) -> true
            else -> !torchEnabled
        }
        return try {
            cm.setTorchMode(cameraId, turnOn)
            torchEnabled = turnOn
            Outcome.Done(if (turnOn) "Включаю фонарик." else "Выключаю фонарик.", "Фонарик")
        } catch (e: Exception) {
            Outcome.Failed("Не удалось переключить фонарик: ${e.message}")
        }
    }

    // ---------- Громкость ----------

    private fun volume(context: Context, t: String): Outcome? {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return null
        val up = Regex("громче|прибавь громкость|увеличь громкость|подними громкость|громкость выше|громкость больше").containsMatchIn(t)
        val down = Regex("тише|убавь громкость|уменьши громкость|громкость ниже|громкость меньше|сделай потише").containsMatchIn(t)
        val mute = Regex("выключи звук|без звука|убери звук|отключи звук|режим без звука").containsMatchIn(t)
        val unmute = Regex("включи звук|верни звук").containsMatchIn(t)
        if (!up && !down && !mute && !unmute) return null

        return try {
            when {
                mute -> {
                    am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI)
                    Outcome.Done("Звук выключен.", "Громкость")
                }
                unmute -> {
                    am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, AudioManager.FLAG_SHOW_UI)
                    Outcome.Done("Звук включён.", "Громкость")
                }
                up -> {
                    am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                    Outcome.Done("Делаю громче.", "Громкость")
                }
                else -> {
                    am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                    Outcome.Done("Делаю тише.", "Громкость")
                }
            }
        } catch (e: Exception) {
            Outcome.Failed("Не удалось изменить громкость: ${e.message}")
        }
    }

    // ---------- Будильник ----------

    private fun alarm(context: Context, t: String): Outcome? {
        if (!t.contains("будильник")) return null
        if (!Regex("поставь|заведи|установи|создай|разбуди").containsMatchIn(t)) return null

        val after = t.substringAfter("будильник")
        val m = Regex("(\\d{1,2})(?:[:.\\s](\\d{2}))?\\s*(утра|вечера|дня|ночи)?").find(after)
            ?: return Outcome.Failed("Скажите время, например: «поставь будильник на 7:30».")

        var hour = m.groupValues[1].toIntOrNull() ?: return Outcome.Failed("Не понял час будильника.")
        val minute = m.groupValues[2].toIntOrNull() ?: 0
        val part = m.groupValues[3]
        if ((part == "вечера" || part == "дня") && hour < 12) hour += 12
        if (part == "ночи" && hour == 12) hour = 0
        if (hour > 23 || minute > 59) return Outcome.Failed("Некорректное время будильника.")

        val intent = Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, hour)
            .putExtra(AlarmClock.EXTRA_MINUTES, minute)
            .putExtra(AlarmClock.EXTRA_MESSAGE, "Орион")
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        return launch(context, intent, "Будильник на %02d:%02d установлен.".format(hour, minute), "Будильник")
    }

    // ---------- Таймер ----------

    private fun timer(context: Context, t: String): Outcome? {
        if (!t.contains("таймер")) return null
        if (!Regex("поставь|заведи|установи|запусти|включи|создай").containsMatchIn(t)) return null

        val m = Regex("(\\d+)\\s*(секунд\\w*|сек|минут\\w*|мин|час\\w*|ч)\\b").find(t)
            ?: return Outcome.Failed("Скажите длительность, например: «поставь таймер на 5 минут».")
        val value = m.groupValues[1].toIntOrNull() ?: return Outcome.Failed("Не понял длительность таймера.")
        val unit = m.groupValues[2]
        val seconds = when {
            unit.startsWith("сек") -> value
            unit.startsWith("мин") -> value * 60
            else -> value * 3600
        }
        if (seconds <= 0 || seconds > 24 * 3600) return Outcome.Failed("Слишком большая длительность таймера.")

        val intent = Intent(AlarmClock.ACTION_SET_TIMER)
            .putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            .putExtra(AlarmClock.EXTRA_MESSAGE, "Орион")
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        val human = when {
            unit.startsWith("сек") -> "$value сек."
            unit.startsWith("мин") -> "$value мин."
            else -> "$value ч."
        }
        return launch(context, intent, "Таймер на $human запущен.", "Таймер")
    }

    // ---------- Звонок ----------

    private fun call(context: Context, t: String, allowRequest: Boolean): Outcome? {
        val m = Regex("^(?:позвони|позвонить|набери|набрать|вызови|вызвать|сделай звонок)\\s+(.+)$").find(t)
            ?: return null
        var target = m.groupValues[1].trim()
        target = target.replace(Regex("^(пожалуйста\\s+|мне\\s+|на\\s+|номеру\\s+|номер\\s+|контакту\\s+|абоненту\\s+)+"), "").trim()
        target = target.replace(Regex("\\s+пожалуйста$"), "").trim()
        if (target.isEmpty()) return Outcome.Failed("Скажите, кому позвонить, например: «позвони маме».")

        val digits = target.replace(Regex("[^+\\d]"), "")
        val looksLikeNumber = digits.length >= 3 && target.replace(Regex("[\\s()\\-+]"), "").all { it.isDigit() }

        if (looksLikeNumber) {
            return placeCall(context, digits, "номер $digits", allowRequest)
        }

        if (!granted(context, Manifest.permission.READ_CONTACTS)) {
            return if (allowRequest) {
                Outcome.NeedPermissions(listOf(Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE))
            } else {
                Outcome.Failed("Нет доступа к контактам. Разрешите «Контакты» в настройках приложения или скажите номер цифрами.")
            }
        }

        val contact = findContact(context, target)
            ?: return Outcome.Failed("Не нашёл контакт «$target» в телефонной книге.")
        return placeCall(context, contact.second, contact.first, allowRequest)
    }

    private fun placeCall(context: Context, number: String, displayName: String, allowRequest: Boolean): Outcome {
        val uri = Uri.parse("tel:" + Uri.encode(number))
        return if (granted(context, Manifest.permission.CALL_PHONE)) {
            // TelecomManager.placeCall works from the background; ACTION_CALL may not.
            if (placeCallViaTelecom(context, number)) {
                Outcome.Done("Звоню: $displayName.", "Звонок")
            } else {
                launch(context, Intent(Intent.ACTION_CALL, uri), "Звоню: $displayName.", "Звонок")
            }
        } else if (allowRequest) {
            Outcome.NeedPermissions(listOf(Manifest.permission.CALL_PHONE))
        } else {
            launch(
                context,
                Intent(Intent.ACTION_DIAL, uri),
                "Открываю номер $displayName в звонилке — нажмите кнопку вызова.",
                "Звонок",
            )
        }
    }

    private fun placeCallViaTelecom(context: Context, number: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val telecomManager = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager ?: return false
        return try {
            telecomManager.placeCall(Uri.fromParts("tel", number, null), Bundle())
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun findContact(context: Context, name: String): Pair<String, String>? {
        val q = normalize(name)
        if (q.isEmpty()) return null
        val stem = if (q.length > 3) q.dropLast(1) else q
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
        )
        val selection =
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} LIKE ? OR " +
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} LIKE ?"
        val args = arrayOf("%$q%", "%$stem%")
        var best: Pair<String, String>? = null
        var bestScore = 0
        try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection, selection, args, null,
            )?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (cursor.moveToNext()) {
                    val display = cursor.getString(nameIdx) ?: continue
                    val number = cursor.getString(numIdx) ?: continue
                    val dn = normalize(display)
                    val score = when {
                        dn == q -> 100
                        dn.contains(q) -> 80
                        q.contains(dn) && dn.length >= 3 -> 70
                        dn.split(" ").any { it.startsWith(stem) && stem.length >= 3 } -> 60
                        else -> 30
                    }
                    if (score > bestScore) {
                        bestScore = score
                        best = display to number
                    }
                }
            }
        } catch (_: Exception) {
            return null
        }
        return best
    }

    // ---------- SMS ----------

    private fun sms(context: Context, t: String, allowRequest: Boolean): Outcome? {
        val m = Regex("^(?:напиши|написать|отправь|отправить)\\s+(?:смс|sms|сообщение|сообщеньку)\\s+(.+)$").find(t)
            ?: return null
        var rest = m.groupValues[1].trim()
        rest = rest.replace(Regex("^(контакту\\s+|абоненту\\s+)"), "").trim()

        var body = ""
        val bodyMatch = Regex("\\s+(?:текст|со текстом|что)\\s+(.+)$").find(rest)
        var namePart = rest
        if (bodyMatch != null) {
            body = bodyMatch.groupValues[1].trim()
            namePart = rest.substring(0, bodyMatch.range.first).trim()
        }

        val digits = namePart.replace(Regex("[^+\\d]"), "")
        val number: String
        val display: String
        if (digits.length >= 3 && namePart.replace(Regex("[\\s()\\-+]"), "").all { it.isDigit() }) {
            number = digits
            display = digits
        } else {
            if (!granted(context, Manifest.permission.READ_CONTACTS)) {
                return if (allowRequest) Outcome.NeedPermissions(listOf(Manifest.permission.READ_CONTACTS))
                else Outcome.Failed("Нет доступа к контактам. Разрешите «Контакты» или укажите номер цифрами.")
            }
            val contact = findContact(context, namePart)
                ?: return Outcome.Failed("Не нашёл контакт «$namePart» для сообщения.")
            number = contact.second
            display = contact.first
        }

        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(number)))
        if (body.isNotEmpty()) intent.putExtra("sms_body", body)
        val msg = if (body.isNotEmpty()) "Открываю SMS для $display с текстом: «$body»."
        else "Открываю SMS для $display."
        return launch(context, intent, msg, "Сообщение")
    }

    // ---------- Привязанные приложения ----------

    /** Frequent commands («открой карты») go straight to the app the user picked. */
    private fun boundSlot(context: Context, t: String): Outcome? {
        val shortcut = AppShortcuts.match(t) ?: return null
        val entry = AppBindingsStore(context).global(shortcut.key) ?: return null
        return launchApp(context, entry)
    }

    /** Opens the app bound to a command; falls back to a helpful message. */
    fun launchApp(context: Context, entry: AppEntry): Outcome {
        val intent = context.packageManager.getLaunchIntentForPackage(entry.packageName)
            ?: return Outcome.Failed("Приложение «${entry.label}» не установлено. Выберите другое во вкладке «Приложения».")
        return launch(context, intent, "Открываю ${entry.label}.", entry.label)
    }

    // ---------- Поиск в интернете ----------

    private fun webSearch(context: Context, t: String): Outcome? {
        val m = Regex("^(?:найди|поищи|загугли|погугли)\\s+(?:в интернете\\s+|в гугле\\s+|в сети\\s+|в google\\s+)?(.+)$").find(t)
            ?: return null
        val query = m.groupValues[1].trim()
        if (query.isEmpty()) return null

        val search = Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, query)
        if (canStart(context, search)) {
            return launch(context, search, "Ищу в интернете: «$query».", "Поиск")
        }
        val url = "https://www.google.com/search?q=" + URLEncoder.encode(query, "UTF-8")
        return launch(context, Intent(Intent.ACTION_VIEW, Uri.parse(url)), "Ищу в интернете: «$query».", "Поиск")
    }

    // ---------- Открыть сайт ----------

    private fun openSite(context: Context, t: String): Outcome? {
        val m = Regex("^(?:открой|зайди на|перейди на)\\s+(?:сайт|вебсайт|веб-сайт|страницу)\\s+(.+)$").find(t)
            ?: return null
        var host = m.groupValues[1].trim().replace(Regex("\\s+"), "")
        if (host.isEmpty()) return null
        if (!host.startsWith("http")) host = "https://$host"
        return launch(context, Intent(Intent.ACTION_VIEW, Uri.parse(host)), "Открываю сайт $host.", "Сайт")
    }

    // ---------- Открыть приложение ----------

    private fun appAliasIntent(target: String): Intent? = when (target) {
        "телефонную книгу", "телефонная книга", "контакты" ->
            Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI)
        "телефон", "звонилку", "набор номера" -> Intent(Intent.ACTION_DIAL)
        "камеру", "фотоаппарат" -> Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
        "настройки" -> Intent(Settings.ACTION_SETTINGS)
        "вайфай", "wifi" -> Intent(Settings.ACTION_WIFI_SETTINGS)
        "блютуз", "bluetooth" -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
        "браузер", "интернет" -> Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com"))
        "галерею", "фотографии" ->
            Intent(Intent.ACTION_VIEW).setDataAndType(MediaStore.Images.Media.INTERNAL_CONTENT_URI, "image/*")
        "календарь" -> Intent(Intent.ACTION_VIEW, CalendarContract.CONTENT_URI)
        "часы", "будильники" -> Intent(AlarmClock.ACTION_SHOW_ALARMS)
        "музыку", "плеер" -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC)
        "почту" -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_EMAIL)
        "карты", "навигатор" -> Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q="))
        "сообщения" -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MESSAGING)
        "калькулятор" -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR)
        else -> null
    }

    private val packageAliases: Map<String, List<String>> = mapOf(
        "ютуб" to listOf("com.google.android.youtube", "app.revanced.android.youtube"),
        "youtube" to listOf("com.google.android.youtube", "app.revanced.android.youtube"),
        "телеграм" to listOf("org.telegram.messenger", "org.telegram.messenger.web", "org.thunderdog.challegram"),
        "telegram" to listOf("org.telegram.messenger", "org.telegram.messenger.web"),
        "ватсап" to listOf("com.whatsapp", "com.whatsapp.w4b"),
        "whatsapp" to listOf("com.whatsapp", "com.whatsapp.w4b"),
        "вконтакте" to listOf("com.vkontakte.android"),
        "вк" to listOf("com.vkontakte.android"),
        "хром" to listOf("com.android.chrome"),
        "chrome" to listOf("com.android.chrome"),
        "плей маркет" to listOf("com.android.vending"),
        "google play" to listOf("com.android.vending"),
    )

    private fun openApp(context: Context, t: String): Outcome? {
        val m = Regex("^(?:открой|открыть|запусти|запустить|включи|включить)\\s+(.+)$").find(t)
            ?: return null
        var target = m.groupValues[1].trim()
        target = target.replace(Regex("^(приложение\\s+|приложуху\\s+|программу\\s+|мне\\s+|пожалуйста\\s+)+"), "").trim()
        target = target.replace(Regex("\\s+пожалуйста$"), "").trim()
        if (target.isEmpty()) return null

        appAliasIntent(target)?.let { intent ->
            return launch(context, intent, "Открываю $target.", "Приложение")
        }
        packageAliases[target]?.let { packages ->
            val pm = context.packageManager
            for (pkg in packages) {
                val intent = pm.getLaunchIntentForPackage(pkg)
                if (intent != null) return launch(context, intent, "Открываю $target.", "Приложение")
            }
            return Outcome.Failed("Приложение «$target» не установлено на телефоне.")
        }

        val pm = context.packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = try {
            pm.queryIntentActivities(launcher, 0)
        } catch (_: Exception) {
            emptyList()
        }
        val q = normalize(target)
        val stem = if (q.length > 3) q.dropLast(1) else q
        var bestPkg: String? = null
        var bestLabel = ""
        var bestScore = 0
        for (info in apps) {
            val label = info.loadLabel(pm).toString()
            val ln = normalize(label)
            val score = when {
                ln == q -> 100
                ln.contains(q) -> 80 + minOf(q.length, 10)
                q.contains(ln) && ln.length >= 3 -> 70
                ln.split(" ").any { it.startsWith(stem) && stem.length >= 3 } -> 55
                else -> 0
            }
            if (score > bestScore) {
                bestScore = score
                bestPkg = info.activityInfo.packageName
                bestLabel = label
            }
        }
        if (bestPkg != null && bestScore >= 55) {
            val intent = pm.getLaunchIntentForPackage(bestPkg)
            if (intent != null) return launch(context, intent, "Открываю «$bestLabel».", "Приложение")
        }
        return Outcome.Failed("Не нашёл приложение «$target» на телефоне. Скажите точное название, как на рабочем столе.")
    }

    // ---------- Вспомогательные ----------

    private fun normalize(value: String): String =
        value.lowercase(Locale("ru")).replace('ё', 'е')
            .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun granted(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    private fun canStart(context: Context, intent: Intent): Boolean =
        intent.resolveActivity(context.packageManager) != null

    private fun launch(context: Context, intent: Intent, successMessage: String, label: String): Outcome {
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            Outcome.Done(successMessage, label)
        } catch (e: Exception) {
            Outcome.Failed("Не удалось выполнить «$label»: ${e.message ?: "приложение не найдено"}")
        }
    }
}
