package com.mobileprograming.teamproject.ui

import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.mobileprograming.teamproject.R

/** Fills a view inflated from view_empty_state. */
fun View.bindEmptyState(
    @DrawableRes icon: Int,
    @StringRes title: Int,
    @StringRes message: Int,
    @StringRes action: Int,
    onAction: () -> Unit
) {
    findViewById<ImageView>(R.id.emptyIcon).setImageResource(icon)
    findViewById<TextView>(R.id.emptyTitle).setText(title)
    findViewById<TextView>(R.id.emptyMessage).setText(message)
    findViewById<Button>(R.id.emptyAction).apply {
        setText(action)
        setOnClickListener { onAction() }
    }
}
