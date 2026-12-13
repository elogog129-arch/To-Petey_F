package com.peteyf.topdf.data

import android.content.Context
import com.peteyf.topdf.convert.LayoutOptions
import com.peteyf.topdf.convert.OrientationMode
import com.peteyf.topdf.convert.PageFormat

object Prefs {

    private const val FILE = "settings"
    private const val KEY_PAGE_FORMAT = "page_format"
    private const val KEY_ORIENTATION = "orientation"
    private const val KEY_MARGIN = "margin_pt"
    private const val KEY_FONT_SIZE = "font_size_pt"
    private const val KEY_PAGE_NUMBERS = "page_numbers"

    fun load(context: Context): LayoutOptions {
        val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val format = runCatching { PageFormat.valueOf(prefs.getString(KEY_PAGE_FORMAT, PageFormat.A4.name)!!) }
            .getOrDefault(PageFormat.A4)
        val orientation = runCatching { OrientationMode.valueOf(prefs.getString(KEY_ORIENTATION, OrientationMode.PORTRAIT.name)!!) }
            .getOrDefault(OrientationMode.PORTRAIT)
        return LayoutOptions(
            pageFormat = format,
            orientation = orientation,
            marginPt = prefs.getFloat(KEY_MARGIN, 56f),
            baseTextSizePt = prefs.getFloat(KEY_FONT_SIZE, 11f),
            pageNumbers = prefs.getBoolean(KEY_PAGE_NUMBERS, true)
        )
    }

    fun save(context: Context, options: LayoutOptions) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PAGE_FORMAT, options.pageFormat.name)
            .putString(KEY_ORIENTATION, options.orientation.name)
            .putFloat(KEY_MARGIN, options.marginPt)
            .putFloat(KEY_FONT_SIZE, options.baseTextSizePt)
            .putBoolean(KEY_PAGE_NUMBERS, options.pageNumbers)
            .apply()
    }
}
