package com.salati.app.audio

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.annotation.RawRes
import androidx.annotation.StringRes
import com.salati.app.R
import com.salati.app.domain.model.AdhanSound

data class BundledAdhan(val id: String, @RawRes val rawRes: Int, @StringRes val label: Int)

object AdhanSoundCatalog {
    val bundled = listOf(
        BundledAdhan("makkah", R.raw.adhan_makkah, R.string.adhan_makkah),
        BundledAdhan("alafasy", R.raw.adhan_alafasy, R.string.adhan_alafasy),
        BundledAdhan("qatami", R.raw.adhan_qatami, R.string.adhan_qatami),
        BundledAdhan("zahrani", R.raw.adhan_zahrani, R.string.adhan_zahrani),
        BundledAdhan("fajr", R.raw.adhan_fajr, R.string.adhan_fajr),
    )

    fun bundledById(id: String?): BundledAdhan = bundled.firstOrNull { it.id == id } ?: bundled.first()

    fun rawUri(context: Context, @RawRes res: Int): Uri =
        Uri.Builder()
            .scheme(ContentResolver.SCHEME_ANDROID_RESOURCE)
            .authority(context.packageName)
            .appendPath(res.toString())
            .build()

    /** Playback URI for a configured sound. Custom files are content:// URIs with persisted permission. */
    fun uriFor(context: Context, sound: AdhanSound): Uri =
        sound.customUri?.let(Uri::parse) ?: rawUri(context, bundledById(sound.bundledId).rawRes)

    fun defaultUri(context: Context): Uri = rawUri(context, bundled.first().rawRes)
}
