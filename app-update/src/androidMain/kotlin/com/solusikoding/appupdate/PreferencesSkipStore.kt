package com.solusikoding.appupdate

import android.content.Context
import androidx.core.content.edit

class PreferencesSkipStore(context: Context) : SkipStore {
    private val preferences by lazy { context.applicationContext.getSharedPreferences("app_update", Context.MODE_PRIVATE) }

    override fun read(): SkippedRelease? {
        val version = preferences.getInt("version", 0)
        return if (version == 0) null else SkippedRelease(version, preferences.getLong("at", 0))
    }

    override fun write(skipped: SkippedRelease) = preferences.edit {
        putInt("version", skipped.versionCode)
        putLong("at", skipped.at)
    }
}
