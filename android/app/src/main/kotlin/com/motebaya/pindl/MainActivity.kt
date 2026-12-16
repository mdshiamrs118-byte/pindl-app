package com.motebaya.pindl

import android.content.Intent
import android.util.Log
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel

/**
 * MainActivity with CORRECT storage handling for Android 10+
 * 
 * CRITICAL FIX: All READ operations use DIRECT FILE ACCESS, not MediaStore queries.
 * 
 * Reason: MediaStore entries have implicit ownership. After app reinstall,
 * the new app instance cannot see MediaStore entries created by the previous
 * installation. However, the actual files still exist on disk and can be
 * accessed directly via java.io.File.
 * 
 * Strategy:
 * - WRITE operations: Use MediaStore API (required on Android 10+)
 * - READ operations: Use direct File access (works regardless of ownership)
 * - DELETE operations: Use direct File.delete() first, then cleanup MediaStore
 */
class MainActivity : FlutterActivity() {
    companion object {
        private const val TAG = "PinDL-MainActivity"
        private const val SHARE_CHANNEL = "com.motebaya.pindl/share"
        private const val LOGIN_CHANNEL = "com.motebaya.pindl/login"
        private const val REQ_LOGIN = 4101
    }

    // Text received through the system share sheet (ACTION_SEND text/plain).
    // Cold start: held here until Dart asks for it (getInitialSharedText).
    // Warm start: pushed straight to Dart from onNewIntent.
    private var pendingSharedText: String? = null
    private var shareChannel: MethodChannel? = null
    private var pendingLoginResult: MethodChannel.Result? = null

    /** Pull shared text out of an intent; null if it is not a text share. */
    private fun extractSharedText(intent: Intent?): String? {
        if (intent == null || intent.action != Intent.ACTION_SEND) return null
        // Re-opening from the recents list replays the original intent —
        // that must not re-trigger a download.
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return null
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)
        // Consume it so activity re-creation cannot deliver it twice.
        intent.removeExtra(Intent.EXTRA_TEXT)
        return text?.takeIf { it.isNotBlank() }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_LOGIN) return
        val pending = pendingLoginResult ?: return
        pendingLoginResult = null
        val cookies = if (resultCode == RESULT_OK) data?.getStringExtra(LoginActivity.EXTRA_COOKIES) else null
        pending.success(cookies) // null = cancelled
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val text = extractSharedText(intent) ?: return
        val channel = shareChannel
        if (channel != null) {
            channel.invokeMethod("onSharedText", text)
        } else {
            pendingSharedText = text
        }
    }

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        // DO NOT call super.configureFlutterEngine() — it triggers
        // GeneratedPluginRegistrant.registerWith() which unconditionally
        // registers FFmpegKitFlutterPlugin. For the lite flavor, the FFmpeg
        // native .so files are stripped, so FFmpegKit's onAttachedToActivity()
        // calls NativeLoader.loadFFmpeg() -> System.loadLibrary("avutil")
        // -> UnsatisfiedLinkError -> fatal Error, killing ALL platform channels.
        //
        // Instead, we manually register each plugin and conditionally include
        // FFmpegKit only for the "ffmpeg" flavor where native libs are present.
        registerPluginsManually(flutterEngine)

        // Phase 11.1: debug-only boot assert (AND-1 silent-kill detector) —
        // resolve every expected plugin class without initializing it and log
        // a LOUD error naming any class an upgrade renamed/moved. No-op in
        // release builds.
        if (BuildConfig.DEBUG) {
            BootPluginAssert.assertRegisteredPlugins(BuildConfig.FLAVOR)
        }

        // Share-sheet channel (cold-start fetch + warm-start push).
        pendingSharedText = extractSharedText(intent)
        shareChannel = MethodChannel(flutterEngine.dartExecutor.binaryMessenger, SHARE_CHANNEL).also { ch ->
            ch.setMethodCallHandler { call, result ->
                when (call.method) {
                    "getInitialSharedText" -> {
                        result.success(pendingSharedText)
                        pendingSharedText = null
                    }
                    else -> result.notImplemented()
                }
            }
        }

        // Login channel: open the WebView login, or wipe its cookies on logout.
        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, LOGIN_CHANNEL).setMethodCallHandler { call, result ->
            when (call.method) {
                "openLogin" -> {
                    if (pendingLoginResult != null) {
                        result.error("BUSY", "Login already open", null)
                    } else {
                        pendingLoginResult = result
                        val i = Intent(this, LoginActivity::class.java)
                            .putExtra(LoginActivity.EXTRA_USER_AGENT, call.argument<String>("userAgent"))
                        @Suppress("DEPRECATION")
                        startActivityForResult(i, REQ_LOGIN)
                    }
                }
                "clearLogin" -> {
                    val cm = android.webkit.CookieManager.getInstance()
                    cm.removeAllCookies { result.success(true) }
                    cm.flush()
                }
                else -> result.notImplemented()
            }
        }

        // Register the media MethodChannel via extracted handler (reusable in background engine)
        MediaChannelHandler(this).register(flutterEngine)
    }

    /**
     * Manual plugin registration — replaces GeneratedPluginRegistrant.
     *
     * Registers all Flutter plugins EXCEPT FFmpegKit for the lite flavor.
     * For the ffmpeg flavor, all plugins including FFmpegKit are registered.
     *
     * Why: GeneratedPluginRegistrant unconditionally registers FFmpegKitFlutterPlugin,
     * but the lite APK has FFmpeg native .so files stripped. When the plugin initializes
     * (onAttachedToActivity -> init -> registerGlobalCallbacks), it triggers
     * FFmpegKitConfig's static initializer which calls System.loadLibrary("avutil"),
     * throwing a fatal UnsatisfiedLinkError that kills the entire plugin system.
     */
    private fun registerPluginsManually(flutterEngine: FlutterEngine) {
        // Core plugins — always registered for both flavors
        // (Phase 12.3/OQ-5: file_picker removed — no Dart call sites ever
        // existed; the SAF comment in pubspec predates the storage design.)
        // Phase 12.3: flutter_plugin_android_lifecycle was file_picker's
        // TRANSITIVE dep — removed from the graph together with it (drift
        // test caught the stale entry on its first real run).
        try {
            flutterEngine.plugins.add(io.flutter.plugins.pathprovider.PathProviderPlugin())
        } catch (e: Exception) {
            Log.e(TAG, "Error registering path_provider", e)
        }
        try {
            flutterEngine.plugins.add(com.baseflow.permissionhandler.PermissionHandlerPlugin())
        } catch (e: Exception) {
            Log.e(TAG, "Error registering permission_handler", e)
        }
        try {
            flutterEngine.plugins.add(io.flutter.plugins.sharedpreferences.SharedPreferencesPlugin())
        } catch (e: Exception) {
            Log.e(TAG, "Error registering shared_preferences", e)
        }
        try {
            flutterEngine.plugins.add(io.flutter.plugins.urllauncher.UrlLauncherPlugin())
        } catch (e: Exception) {
            Log.e(TAG, "Error registering url_launcher", e)
        }
        try {
            flutterEngine.plugins.add(io.flutter.plugins.videoplayer.VideoPlayerPlugin())
        } catch (e: Exception) {
            Log.e(TAG, "Error registering video_player", e)
        }

        // flutter_foreground_task — always registered for both flavors
        try {
            flutterEngine.plugins.add(com.pravera.flutter_foreground_task.FlutterForegroundTaskPlugin())
        } catch (e: Exception) {
            Log.e(TAG, "Error registering flutter_foreground_task", e)
        }

        // flutter_local_notifications — for progress bar + completion heads-up
        try {
            flutterEngine.plugins.add(com.dexterous.flutterlocalnotifications.FlutterLocalNotificationsPlugin())
        } catch (e: Exception) {
            Log.e(TAG, "Error registering flutter_local_notifications", e)
        }

        // FFmpegKit — only register for the "ffmpeg" flavor where native libs are present
        if (BuildConfig.FLAVOR == "ffmpeg") {
            Log.i(TAG, "FFmpeg flavor: registering FFmpegKitFlutterPlugin")
            try {
                flutterEngine.plugins.add(com.antonkarpenko.ffmpegkit.FFmpegKitFlutterPlugin())
            } catch (e: Exception) {
                Log.e(TAG, "Error registering FFmpegKit", e)
            }
        } else {
            Log.i(TAG, "Lite flavor: skipping FFmpegKit plugin registration (native libs stripped)")
        }
    }
}
