package com.mobileprograming.teamproject.feature.placement

import android.content.Context

/** Reads settings saved by older app versions until they are saved to the server. */
internal class FurnitureDoorPreferences(context: Context) {
    private val preferences = context.getSharedPreferences("furniture_doors", Context.MODE_PRIVATE)

    fun get(id: String?): FurnitureDoor {
        val value = id?.let { preferences.getString(it, null) }
        return FurnitureDoor.entries.firstOrNull { it.name == value } ?: FurnitureDoor.NONE
    }

    fun clear(id: String) {
        preferences.edit().remove(id).apply()
    }
}
