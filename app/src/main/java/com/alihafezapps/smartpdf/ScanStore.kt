package com.alihafezapps.smartpdf

import android.content.Context
import java.io.File

object ScanStore {
    private const val PREFS = "smartpdf_prefs"
    private const val KEY_DARK = "dark_mode"
    private const val KEY_EN = "lang_en"
    private const val KEY_DEFAULT_FILTER = "def_filter"
    private const val KEY_DEFAULT_SIZE = "def_size"
    private const val KEY_DEFAULT_QUALITY = "def_quality"
    private const val INDEX_FILE = "smartpdf_index.json"

    fun isDark(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_DARK, true)

    fun setDark(ctx: Context, dark: Boolean) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_DARK, dark).apply()
    }

    fun isEnglish(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_EN, false)

    fun setEnglish(ctx: Context, en: Boolean) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_EN, en).apply()
    }

    fun defaultFilter(ctx: Context): ScanFilter =
        ScanFilter.fromKey(ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_DEFAULT_FILTER, ScanFilter.MAGIC.key))

    fun setDefaultFilter(ctx: Context, filter: ScanFilter) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_DEFAULT_FILTER, filter.key).apply()
    }

    fun defaultPageSize(ctx: Context): PageSizeOption =
        PageSizeOption.fromKey(ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_DEFAULT_SIZE, PageSizeOption.A4.key))

    fun setDefaultPageSize(ctx: Context, size: PageSizeOption) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_DEFAULT_SIZE, size.key).apply()
    }

    fun defaultQuality(ctx: Context): PdfQuality =
        PdfQuality.fromKey(ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_DEFAULT_QUALITY, PdfQuality.BALANCED.key))

    fun setDefaultQuality(ctx: Context, quality: PdfQuality) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_DEFAULT_QUALITY, quality.key).apply()
    }

    fun loadLibrary(ctx: Context): SmartPdfLibrary {
        val f = File(ctx.filesDir, INDEX_FILE)
        if (!f.exists()) return SmartPdfLibrary()
        return runCatching {
            val raw = f.readText(Charsets.UTF_8)
            SmartPdfEngine.parseLibrary(raw) ?: SmartPdfLibrary()
        }.getOrElse { SmartPdfLibrary() }
    }

    fun saveLibrary(ctx: Context, lib: SmartPdfLibrary) {
        runCatching {
            val tmp = File(ctx.filesDir, "$INDEX_FILE.tmp")
            val target = File(ctx.filesDir, INDEX_FILE)
            tmp.writeText(SmartPdfEngine.serializeLibrary(lib), Charsets.UTF_8)
            if (!tmp.renameTo(target)) {
                target.writeText(tmp.readText(Charsets.UTF_8), Charsets.UTF_8)
                tmp.delete()
            }
        }
    }
}
