package com.peteyf.topdf

import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.CheckBox
import androidx.appcompat.app.AppCompatActivity
import com.peteyf.topdf.convert.LayoutOptions
import com.peteyf.topdf.convert.OrientationMode
import com.peteyf.topdf.convert.PageFormat
import com.peteyf.topdf.data.Prefs
import com.peteyf.topdf.databinding.ActivitySettingsBinding

class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        val saved = Prefs.load(this)

        binding.spinPageSize.adapter = spinnerAdapter(PageFormat.entries.map { it.label })
        binding.spinOrientation.adapter = spinnerAdapter(OrientationMode.entries.map { it.label })
        binding.spinMargin.adapter = spinnerAdapter(listOf("Narrow (0.5 in)", "Normal (0.78 in)", "Wide (1 in)"))
        binding.spinFont.adapter = spinnerAdapter(listOf("10 pt", "11 pt", "12 pt", "13 pt", "14 pt"))

        binding.spinPageSize.setSelection(PageFormat.entries.indexOf(saved.pageFormat).coerceAtLeast(0))
        binding.spinOrientation.setSelection(OrientationMode.entries.indexOf(saved.orientation).coerceAtLeast(0))
        binding.spinMargin.setSelection(
            when {
                saved.marginPt <= 40f -> 0
                saved.marginPt >= 70f -> 2
                else -> 1
            }
        )
        binding.spinFont.setSelection(
            when {
                saved.baseTextSizePt <= 10.5f -> 0
                saved.baseTextSizePt <= 11.5f -> 1
                saved.baseTextSizePt <= 12.5f -> 2
                saved.baseTextSizePt <= 13.5f -> 3
                else -> 4
            }
        )
        binding.chkPageNumbers.isChecked = saved.pageNumbers

        val listener = { save() }
        binding.spinPageSize.onItemSelectedListener = SpinnerListener(listener)
        binding.spinOrientation.onItemSelectedListener = SpinnerListener(listener)
        binding.spinMargin.onItemSelectedListener = SpinnerListener(listener)
        binding.spinFont.onItemSelectedListener = SpinnerListener(listener)
        binding.chkPageNumbers.setOnClickListener { save() }
    }

    private class SpinnerListener(private val onChange: () -> Unit) : AdapterView.OnItemSelectedListener {
        override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
            onChange()
        }

        override fun onNothingSelected(parent: AdapterView<*>?) {}
    }

    private fun save() {
        val marginValues = floatArrayOf(36f, 56f, 72f)
        val fontValues = floatArrayOf(10f, 11f, 12f, 13f, 14f)
        val formats = PageFormat.entries.toTypedArray()
        val orientations = OrientationMode.entries.toTypedArray()
        Prefs.save(
            this,
            LayoutOptions(
                pageFormat = formats[binding.spinPageSize.selectedItemPosition.coerceIn(0, formats.size - 1)],
                orientation = orientations[binding.spinOrientation.selectedItemPosition.coerceIn(0, orientations.size - 1)],
                marginPt = marginValues[binding.spinMargin.selectedItemPosition.coerceIn(0, marginValues.size - 1)],
                baseTextSizePt = fontValues[binding.spinFont.selectedItemPosition.coerceIn(0, fontValues.size - 1)],
                pageNumbers = (binding.chkPageNumbers as CheckBox).isChecked
            )
        )
    }

    private fun spinnerAdapter(items: List<String>): ArrayAdapter<String> {
        return ArrayAdapter(this, android.R.layout.simple_spinner_item, items).apply {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }
}
