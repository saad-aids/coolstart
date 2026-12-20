package com.zerocrank.coldstart

import android.content.Context

data class EmergencyContact(
    val name: String = "",
    val email: String = "",
    val phone: String = "",
) {
    val hasPhone: Boolean get() = phone.isNotBlank()
    val hasAny: Boolean get() = name.isNotBlank() || email.isNotBlank() || phone.isNotBlank()
}

class EmergencyContactStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): EmergencyContact = EmergencyContact(
        name = prefs.getString(KEY_NAME, "").orEmpty(),
        email = prefs.getString(KEY_EMAIL, "").orEmpty(),
        phone = prefs.getString(KEY_PHONE, "").orEmpty(),
    )

    fun save(contact: EmergencyContact) {
        prefs.edit()
            .putString(KEY_NAME, contact.name.trim())
            .putString(KEY_EMAIL, contact.email.trim())
            .putString(KEY_PHONE, contact.phone.trim())
            .apply()
    }

    private companion object {
        const val PREFS_NAME = "coldstart_emergency_contact"
        const val KEY_NAME = "name"
        const val KEY_EMAIL = "email"
        const val KEY_PHONE = "phone"
    }
}
