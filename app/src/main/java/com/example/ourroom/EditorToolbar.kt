package com.example.ourroom

import android.app.Activity
import android.view.View
import android.widget.TextView
import androidx.annotation.StringRes
import com.mobileprograming.teamproject.R

/** Fills the toolbar included from view_editor_toolbar. */
internal fun Activity.bindEditorToolbar(@StringRes title: Int) {
    findViewById<TextView>(R.id.editorTitle).setText(title)
    findViewById<View>(R.id.editorBack).setOnClickListener { finish() }
}
