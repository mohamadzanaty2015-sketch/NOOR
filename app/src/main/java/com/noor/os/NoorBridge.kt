package com.noor.os

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.util.Base64
import android.webkit.JavascriptInterface
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream

/**
 * الجسر بين واجهة نور (JavaScript) ونظام أندرويد.
 * كل دالة عليها @JavascriptInterface يمكن استدعاؤها من الواجهة: Noor.اسم_الدالة()
 */
class NoorBridge(private val act: Activity) {

    private val pm: PackageManager get() = act.packageManager
    private val audio: AudioManager get() = act.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private fun launcherQuery(): List<android.content.pm.ResolveInfo> =
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)

    private fun start(i: Intent): Boolean = try {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        act.startActivity(i)
        true
    } catch (e: Exception) {
        false
    }

    private fun iconToData(d: Drawable): String {
        val size = 108
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        d.setBounds(0, 0, size, size)
        d.draw(c)
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        bmp.recycle()
        return "data:image/png;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    // ===== التطبيقات المثبتة =====

    @JavascriptInterface
    fun appCount(): Int = launcherQuery().size

    @JavascriptInterface
    fun getApps(): String {
        val arr = JSONArray()
        for (ri in launcherQuery()) {
            val pkg = ri.activityInfo.packageName
            if (pkg == act.packageName) continue
            val o = JSONObject()
            o.put("label", ri.loadLabel(pm).toString())
            o.put("pkg", pkg)
            o.put("cls", ri.activityInfo.name)
            o.put("cat", if (Build.VERSION.SDK_INT >= 26) ri.activityInfo.applicationInfo.category else -1)
            o.put("icon", try { iconToData(ri.loadIcon(pm)) } catch (e: Exception) { "" })
            arr.put(o)
        }
        return arr.toString()
    }

    @JavascriptInterface
    fun launch(pkg: String, cls: String): Boolean {
        val i = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setClassName(pkg, cls)
            .addFlags(Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return start(i)
    }

    @JavascriptInterface
    fun launchPkg(pkg: String): Boolean {
        val i = pm.getLaunchIntentForPackage(pkg) ?: return false
        return start(i)
    }

    @JavascriptInterface
    fun appInfo(pkg: String): Boolean =
        start(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")))

    /** يبحث عن تطبيق مثبت يحتوي اسمه على إحدى الكلمات، وإلا يفتح المتجر للبحث */
    @JavascriptInterface
    fun findAndOpen(keywordsCsv: String, storeQuery: String): Boolean {
        val words = keywordsCsv.split(",").map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        for (ri in launcherQuery()) {
            val label = ri.loadLabel(pm).toString().lowercase()
            if (words.any { label.contains(it) }) {
                return launch(ri.activityInfo.packageName, ri.activityInfo.name)
            }
        }
        return start(Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=" + Uri.encode(storeQuery))))
    }

    // ===== التطبيقات الأساسية =====

    @JavascriptInterface
    fun openCategory(cat: String): Boolean {
        val c = when (cat) {
            "messaging" -> Intent.CATEGORY_APP_MESSAGING
            "browser" -> Intent.CATEGORY_APP_BROWSER
            "gallery" -> Intent.CATEGORY_APP_GALLERY
            "calendar" -> Intent.CATEGORY_APP_CALENDAR
            "contacts" -> Intent.CATEGORY_APP_CONTACTS
            else -> return false
        }
        return start(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, c))
    }

    /** يفتح شاشة الاتصال في النظام والرقم مكتوب (لا يحتاج أي إذن) */
    @JavascriptInterface
    fun dial(number: String): Boolean =
        start(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number))))

    @JavascriptInterface
    fun openCamera(): Boolean = start(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))

    @JavascriptInterface
    fun openClock(): Boolean = start(Intent(AlarmClock.ACTION_SHOW_ALARMS))

    @JavascriptInterface
    fun openStore(): Boolean =
        launchPkg("com.android.vending") || start(Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=apps")))

    @JavascriptInterface
    fun openFiles(): Boolean {
        val candidates = listOf(
            "com.sec.android.app.myfiles",          // سامسونج
            "com.google.android.apps.nbu.files",    // Files by Google
            "com.mi.android.globalFileexplorer",    // شاومي
            "com.google.android.documentsui",
            "com.android.documentsui"
        )
        for (p in candidates) if (launchPkg(p)) return true
        return false
    }

    // ===== مركز التحكم =====

    @JavascriptInterface
    fun panel(name: String): Boolean {
        val action = when (name) {
            "wifi" -> if (Build.VERSION.SDK_INT >= 29) Settings.Panel.ACTION_WIFI else Settings.ACTION_WIFI_SETTINGS
            "internet" -> if (Build.VERSION.SDK_INT >= 29) Settings.Panel.ACTION_INTERNET_CONNECTIVITY else Settings.ACTION_WIRELESS_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "dnd" -> "android.settings.ZEN_MODE_SETTINGS"
            "home" -> Settings.ACTION_HOME_SETTINGS
            "display" -> Settings.ACTION_DISPLAY_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        return start(Intent(action)) || start(Intent(Settings.ACTION_SETTINGS))
    }

    @JavascriptInterface
    fun torch(on: Boolean): Boolean = try {
        val cm = act.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val id = cm.cameraIdList.firstOrNull {
            cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
        if (id == null) false else { cm.setTorchMode(id, on); true }
    } catch (e: Exception) {
        false
    }

    /** سطوع نافذة نور (من 0.05 إلى 1) */
    @JavascriptInterface
    fun setBrightness(v: Float) {
        act.runOnUiThread {
            val lp = act.window.attributes
            lp.screenBrightness = v.coerceIn(0.05f, 1f)
            act.window.attributes = lp
        }
    }

    @JavascriptInterface
    fun getVolume(): Int {
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        return if (max == 0) 0 else audio.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 / max
    }

    @JavascriptInterface
    fun setVolume(percent: Int) {
        try {
            val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, percent.coerceIn(0, 100) * max / 100, 0)
        } catch (e: SecurityException) {
            // وضع عدم الإزعاج قد يمنع تغيير الصوت
        }
    }

    // ===== معلومات الجهاز =====

    @JavascriptInterface
    fun battery(): Int = try {
        (act.getSystemService(Context.BATTERY_SERVICE) as BatteryManager)
            .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    } catch (e: Exception) {
        -1
    }

    @JavascriptInterface
    fun isDefaultHome(): Boolean {
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val r = pm.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY)
        return r?.activityInfo?.packageName == act.packageName
    }

    @JavascriptInterface
    fun toast(msg: String) {
        act.runOnUiThread { Toast.makeText(act, msg, Toast.LENGTH_SHORT).show() }
    }
}
