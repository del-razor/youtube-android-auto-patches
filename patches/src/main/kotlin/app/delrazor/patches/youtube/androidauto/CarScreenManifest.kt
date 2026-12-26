package app.delrazor.patches.youtube.androidauto

import app.morphe.patcher.xml.ResourceXml

private const val CAR_VIDEO_SERVICE_CLASS =
    "app.delrazor.extension.youtube.androidauto.CarVideoService"

private const val MEDIA_SERVICE_CLASS =
    "app.delrazor.extension.youtube.androidauto.AndroidAutoMediaService"

/** Kinds of car entry the car screen needs in the car app description. Same as Fermata Auto. */
internal val CAR_SCREEN_USES = listOf("service", "projection")

/**
 * Adds a "projection" entry for Android Auto: a service that the unofficial Android Auto SDK
 * (bundled in the extension) uses to draw a full screen on the car display. The car screen opens
 * the app's own launcher activity on it.
 *
 * @param label The name shown in the Android Auto launcher: text, or a reference such as
 * `@string/app_name`.
 */
internal fun ResourceXml.addCarScreen(label: String) {
    val application = elements("application").first()

    // The car screen opens the app on a private virtual display. Android only lets an
    // activity open on such a display when it is marked allowEmbedded, otherwise:
    // "SecurityException: Permission Denial: starting Intent ... with launchDisplayId".
    // Mark every activity, so the app can open its other screens there too.
    elements("activity").forEach { activity ->
        activity.setAttribute("android:allowEmbedded", "true")
    }

    // Android refuses the first window on a virtual display unless the caller holds a
    // system permission. Shizuku runs that one launch as the phone's shell user.
    // These are the entries the Shizuku client library declares in its own manifest.
    application.parent!!.insertChild(application.index, "uses-permission") {
        setAttribute("android:name", "moe.shizuku.manager.permission.API_V23")
    }
    application.appendChild("meta-data") {
        setAttribute("android:name", "moe.shizuku.client.V3_SUPPORT")
        setAttribute("android:value", "true")
    }
    // Shizuku hands its link to the app through this provider, at "<package>.shizuku".
    // The official package rename patch also renames authorities that start with the
    // old package name, so this stays right whichever patch runs first.
    val packageName = application.parent!!.attribute("package")!!
    application.appendChild("provider") {
        setAttribute("android:name", "rikka.shizuku.ShizukuProvider")
        setAttribute("android:authorities", "$packageName.shizuku")
        setAttribute("android:multiprocess", "false")
        setAttribute("android:enabled", "true")
        setAttribute("android:exported", "true")
        setAttribute("android:permission", "android.permission.INTERACT_ACROSS_USERS_FULL")
    }

    application.appendChild("service") {
        setAttribute("android:name", CAR_VIDEO_SERVICE_CLASS)
        setAttribute("android:label", label)
        setAttribute("android:exported", "true")
        appendChild("intent-filter") {
            appendChild("action") {
                setAttribute("android:name", "android.intent.action.MAIN")
            }
            appendChild("category") {
                setAttribute("android:name", "com.google.android.gms.car.category.CATEGORY_PROJECTION")
            }
            appendChild("category") {
                setAttribute("android:name", "com.google.android.gms.car.category.CATEGORY_PROJECTION_OEM")
            }
        }
    }
}

/**
 * Adds the media service that mirrors what the app plays to Android Auto: title, artwork and
 * play, pause, skip and seek controls. The car app description must declare the "media" use too.
 */
internal fun ResourceXml.addMediaControls() {
    elements("application").first().appendChild("service") {
        setAttribute("android:name", MEDIA_SERVICE_CLASS)
        // Android Auto runs in another app, so the service must be exported.
        // The service itself only answers callers it trusts (see the extension).
        setAttribute("android:exported", "true")
        appendChild("intent-filter") {
            appendChild("action") {
                setAttribute("android:name", MEDIA_BROWSER_ACTION)
            }
        }
    }
}
