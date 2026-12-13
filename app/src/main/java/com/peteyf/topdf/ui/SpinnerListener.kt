package com.peteyf.topdf.ui

import android.view.View
import android.widget.AdapterView

class SpinnerListener(private val onChange: (Any?) -> Unit) : AdapterView.OnItemSelectedListener {
    override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
        onChange(position)
    }

    override fun onNothingSelected(parent: AdapterView<*>?) {
    }
}
