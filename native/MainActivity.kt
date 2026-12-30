package com.noor.noor

import android.content.Intent
import android.provider.Settings
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel

class MainActivity : FlutterActivity() {
    override fun configureFlutterEngine(engine: FlutterEngine) {
        super.configureFlutterEngine(engine)
        MethodChannel(engine.dartExecutor.binaryMessenger, "noor").setMethodCallHandler { call, res ->
            when (call.method) {
                "access" -> { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); res.success(null) }
                "share" -> {
                    val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, call.arguments as String)
                    startActivity(Intent.createChooser(i, null)); res.success(null)
                }
                "apps" -> {
                    val q = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    res.success(packageManager.queryIntentActivities(q, 0).map {
                        mapOf("id" to it.activityInfo.packageName, "name" to it.loadLabel(packageManager).toString())
                    }.distinctBy { it["id"] }.sortedBy { it["name"] })
                }
                else -> res.notImplemented()
            }
        }
    }
}
