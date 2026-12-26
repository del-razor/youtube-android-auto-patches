package app.delrazor.patches.all.projection

import app.delrazor.patches.youtube.androidauto.CAR_SCREEN_USES
import app.delrazor.patches.youtube.androidauto.MEDIA_BROWSER_ACTION
import app.delrazor.patches.youtube.androidauto.addCarScreen
import app.delrazor.patches.youtube.androidauto.addMediaControls
import app.delrazor.patches.youtube.androidauto.carAudioSyncHookPatch
import app.delrazor.patches.youtube.androidauto.hookMediaSessions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.booleanOption
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceFile
import app.morphe.patcher.patch.resourceXml
import app.morphe.patcher.xml.XmlElement

private const val CAR_DESCRIPTION_KEY = "com.google.android.gms.car.application"
private const val CAR_DESCRIPTION_NAME = "delrazor_projection_app_desc"
private const val PROJECTION_CATEGORY = "com.google.android.gms.car.category.CATEGORY_PROJECTION"

/** Adds [uses] to the app's car description, and creates it if the app has none. */
private fun declareCarUses(application: XmlElement, uses: List<String>) {
    val existing = application.children("meta-data")
        .firstOrNull { it.attribute("android:name") == CAR_DESCRIPTION_KEY }

    if (existing == null) {
        resourceFile("res/xml/$CAR_DESCRIPTION_NAME.xml", false).apply {
            parentFile.mkdirs()
            writeText(
                uses.joinToString(
                    separator = "\n",
                    prefix = "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<automotiveApp>\n",
                    postfix = "\n</automotiveApp>",
                ) { "    <uses name=\"$it\" />" }
            )
        }
        application.appendChild("meta-data") {
            setAttribute("android:name", CAR_DESCRIPTION_KEY)
            setAttribute("android:resource", "@xml/$CAR_DESCRIPTION_NAME")
        }
        return
    }

    // The app already works with Android Auto in another way, such as audio. Keep that.
    val reference = existing.attribute("android:resource")
        ?: throw PatchException("The app's $CAR_DESCRIPTION_KEY entry has no resource.")
    resourceXml("res/xml/${reference.substringAfterLast('/')}.xml").use { description ->
        val declared = description.elements("uses").mapNotNull { it.attribute("name") }.toSet()
        (uses - declared).forEach { use ->
            description.root.appendChild("uses") { setAttribute("name", use) }
        }
    }
}

/**
 * The "Android Auto video" car screen for any app. There is no `compatibleWith`, so Morphe offers it
 * for every app, and it is off by default.
 */
@Suppress("unused")
val projectionPatch = patch(
    name = "Android Auto projection",
    description = "Shows the whole app on an Android Auto screen, used by touch, for example on a " +
            "back-seat display. Works on any app. The picture follows the display's own 'video " +
            "allowed' signal. Needs Shizuku, and the patched app installed with the Play Store as " +
            "installer.",
    default = false,
) {
    // Also adds the extension.
    dependsOn(carAudioSyncHookPatch)

    val mediaControls by booleanOption(
        key = "mediaControls",
        default = true,
        title = "Media controls",
        description = "Also adds a media entry, so Android Auto can show play, pause and skip next to " +
                "the map while the app keeps playing. Turn off for apps that play nothing. Ignored " +
                "when the app has its own media entry.",
        required = true,
    )

    execute {
        resourceXml("AndroidManifest.xml").use { manifest ->
            if (manifest.elements("category").any { it.attribute("android:name") == PROJECTION_CATEGORY }) {
                throw PatchException(
                    "This app already has an Android Auto projection screen. For YouTube, use " +
                            "either this patch or \"Android Auto video\", not both."
                )
            }
            val application = manifest.elements("application").first()
            val hasMediaEntry = manifest.elements("action")
                .any { it.attribute("android:name") == MEDIA_BROWSER_ACTION }
            val addMedia = mediaControls == true && !hasMediaEntry

            declareCarUses(application, if (addMedia) CAR_SCREEN_USES + "media" else CAR_SCREEN_USES)
            manifest.addCarScreen(
                label = application.attribute("android:label")
                    ?: application.parent!!.attribute("package")!!
            )
            if (addMedia) manifest.addMediaControls()
        }

        // Lets the car's play, pause and skip buttons work. Apps without media have none to hook.
        hookMediaSessions()
    }
}
