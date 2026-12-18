package com.peopleradar.logger.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File

fun openAppSettings(context: Context) = open(
    context,
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
)

/** Opens a settings page, falling back to the app's own page on phones that lack it. */
fun openSettings(context: Context, action: String) {
    if (!open(context, Intent(action))) openAppSettings(context)
}

private fun open(context: Context, intent: Intent): Boolean =
    runCatching { context.startActivity(intent) }.isSuccess

fun shareCsv(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/csv")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(file.name, uri)
    context.startActivity(Intent.createChooser(send, "Share ${file.name}"))
}
