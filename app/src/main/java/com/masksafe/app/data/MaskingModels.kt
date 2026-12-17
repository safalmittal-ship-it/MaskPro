package com.masksafe.app.data

import android.graphics.RectF
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class RedactionType {
    BLACKOUT,
    WHITEOUT,
    BLUR
}

enum class EntityType {
    AADHAAR_FIRST_8,
    AADHAAR_LAST_4,
    PAN_CARD,
    PHONE_NUMBER,
    EMAIL_ADDRESS,
    DATE_OF_BIRTH,
    MANUAL_SELECTION
}

data class RedactionBox(
    val id: String = UUID.randomUUID().toString(),
    val rect: RectF,
    val type: RedactionType = RedactionType.BLACKOUT,
    val label: String,
    val entityType: EntityType,
    val isEnabled: Boolean = true
)

data class DetectedEntity(
    val text: String,
    val rect: RectF,
    val entityType: EntityType,
    val displayName: String
)

data class WatermarkConfig(
    val isEnabled: Boolean = true,
    val text: String = "ONLY FOR HOTEL CHECK-IN",
    val includeDate: Boolean = true,
    val dateText: String = SimpleDateFormat("dd-MMM-yyyy", Locale.US).format(Date()),
    val opacity: Float = 0.28f,
    val isRepeated: Boolean = true,
    val rotationDegrees: Float = -30f
) {
    val fullDisplayText: String
        get() = if (includeDate && dateText.isNotBlank()) {
            "$text · $dateText"
        } else {
            text
        }
}

enum class WatermarkPreset(val title: String, val purposeText: String) {
    HOTEL("Hotel Check-in", "ONLY FOR HOTEL CHECK-IN"),
    SIM("SIM Card KYC", "ONLY FOR SIM VERIFICATION"),
    BANK("Bank Account / KYC", "ONLY FOR BANK ACCOUNT OPENING / KYC"),
    RENTAL("House / Flat Rental", "ONLY FOR TENANT RENTAL AGREEMENT"),
    VEHICLE("Car / Bike Rental", "ONLY FOR VEHICLE RENTAL"),
    JOB("Job / Background Check", "ONLY FOR EMPLOYMENT VERIFICATION"),
    CUSTOM("Custom Purpose", "")
}
