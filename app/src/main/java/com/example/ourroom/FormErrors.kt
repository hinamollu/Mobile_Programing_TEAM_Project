package com.example.ourroom

import android.view.View
import android.widget.EditText
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged

/** Outlines this field's Form.Field container in red, shows [message] in [error] and focuses the field. */
internal fun EditText.showFieldError(error: TextView, message: String) {
    (parent as View).isActivated = true
    error.text = message
    error.isVisible = true
    requestFocus()
}

/** Hides this error and clears the red outline of [fields] as soon as any of them is edited. */
internal fun TextView.hideOnEdit(vararg fields: EditText) {
    fields.forEach { field ->
        field.doAfterTextChanged {
            isVisible = false
            fields.forEach { (it.parent as View).isActivated = false }
        }
    }
}
