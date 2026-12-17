package com.masksafe.app.engine

import android.graphics.RectF
import com.google.mlkit.vision.text.Text
import com.masksafe.app.data.DetectedEntity
import com.masksafe.app.data.EntityType
import com.masksafe.app.data.RedactionBox
import com.masksafe.app.data.RedactionType
import java.util.regex.Pattern

object IdDetectionEngine {

    private val PAN_PATTERN = Pattern.compile("\\b[A-Z]{5}[0-9]{4}[A-Z]\\b")
    private val PHONE_PATTERN = Pattern.compile("\\b(?:\\+?91[\\-\\s]?)?[6-9]\\d{9}\\b")
    private val EMAIL_PATTERN = Pattern.compile("\\b[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}\\b")
    private val DOB_PATTERN = Pattern.compile("\\b(?:DOB|D\\.O\\.B|Date of Birth)?[\\s:]*(\\d{2}[/\\-\\.]\\d{2}[/\\-\\.]\\d{4})\\b", Pattern.CASE_INSENSITIVE)

    fun scanDocument(visionText: Text): List<RedactionBox> {
        val detectedBoxes = mutableListOf<RedactionBox>()

        // 1. Scan for Aadhaar (UIDAI compliance - Mask first 8 digits, retain last 4)
        scanForAadhaar(visionText, detectedBoxes)

        // 2. Scan for PAN, Phone, Email, DOB across lines and elements
        for (block in visionText.textBlocks) {
            for (line in block.lines) {
                val lineText = line.text.trim()

                // Check PAN
                val panMatcher = PAN_PATTERN.matcher(lineText.uppercase())
                while (panMatcher.find()) {
                    line.boundingBox?.let { rect ->
                        detectedBoxes.add(
                            RedactionBox(
                                rect = RectF(rect),
                                type = RedactionType.BLACKOUT,
                                label = "PAN Number (${panMatcher.group()})",
                                entityType = EntityType.PAN_CARD
                            )
                        )
                    }
                }

                // Check Phone
                val phoneMatcher = PHONE_PATTERN.matcher(lineText)
                while (phoneMatcher.find()) {
                    line.boundingBox?.let { rect ->
                        detectedBoxes.add(
                            RedactionBox(
                                rect = RectF(rect),
                                type = RedactionType.BLACKOUT,
                                label = "Phone (${phoneMatcher.group()})",
                                entityType = EntityType.PHONE_NUMBER
                            )
                        )
                    }
                }

                // Check Email
                val emailMatcher = EMAIL_PATTERN.matcher(lineText)
                while (emailMatcher.find()) {
                    line.boundingBox?.let { rect ->
                        detectedBoxes.add(
                            RedactionBox(
                                rect = RectF(rect),
                                type = RedactionType.BLACKOUT,
                                label = "Email (${emailMatcher.group()})",
                                entityType = EntityType.EMAIL_ADDRESS
                            )
                        )
                    }
                }

                // Check DOB
                val dobMatcher = DOB_PATTERN.matcher(lineText)
                while (dobMatcher.find()) {
                    line.boundingBox?.let { rect ->
                        detectedBoxes.add(
                            RedactionBox(
                                rect = RectF(rect),
                                type = RedactionType.BLACKOUT,
                                label = "Date of Birth (${dobMatcher.group(1) ?: dobMatcher.group()})",
                                entityType = EntityType.DATE_OF_BIRTH
                            )
                        )
                    }
                }
            }
        }

        return detectedBoxes
    }

    private fun scanForAadhaar(visionText: Text, outList: MutableList<RedactionBox>) {
        // Pattern 1: Elements within a line representing 4-digit groups (e.g. "1234", "5678", "9012")
        for (block in visionText.textBlocks) {
            for (line in block.lines) {
                val elements = line.elements
                val cleanElements = elements.map { it.text.filter { c -> c.isDigit() } }

                // Check if line contains 3 consecutive 4-digit blocks
                for (i in 0..cleanElements.size - 3) {
                    if (cleanElements[i].length == 4 &&
                        cleanElements[i + 1].length == 4 &&
                        cleanElements[i + 2].length == 4
                    ) {
                        // We found Aadhaar: element[i], element[i+1], element[i+2]
                        // Element i (1st 4 digits) -> Redact
                        elements[i].boundingBox?.let { r1 ->
                            outList.add(
                                RedactionBox(
                                    rect = RectF(r1),
                                    type = RedactionType.BLACKOUT,
                                    label = "Aadhaar: Digits 1-4 (${cleanElements[i]})",
                                    entityType = EntityType.AADHAAR_FIRST_8
                                )
                            )
                        }
                        // Element i+1 (2nd 4 digits) -> Redact
                        elements[i + 1].boundingBox?.let { r2 ->
                            outList.add(
                                RedactionBox(
                                    rect = RectF(r2),
                                    type = RedactionType.BLACKOUT,
                                    label = "Aadhaar: Digits 5-8 (${cleanElements[i + 1]})",
                                    entityType = EntityType.AADHAAR_FIRST_8
                                )
                            )
                        }
                        // Element i+2 (last 4 digits) -> KEPT VISIBLE (Legal Masked Aadhaar)
                        return
                    }
                }

                // Pattern 2: Continuous or hyphenated 12 digits in single text element/line
                val digitsOnly = line.text.filter { it.isDigit() }
                if (digitsOnly.length == 12 && (digitsOnly.startsWith("2") || digitsOnly.startsWith("3") ||
                            digitsOnly.startsWith("4") || digitsOnly.startsWith("5") ||
                            digitsOnly.startsWith("6") || digitsOnly.startsWith("7") ||
                            digitsOnly.startsWith("8") || digitsOnly.startsWith("9"))
                ) {
                    line.boundingBox?.let { fullRect ->
                        // Redact the first 67% horizontally to mask the first 8 digits and leave the last 4 digits
                        val left = fullRect.left.toFloat()
                        val top = fullRect.top.toFloat()
                        val width = (fullRect.right - fullRect.left).toFloat()
                        val bottom = fullRect.bottom.toFloat()

                        val maskWidth = width * 0.68f
                        val first8Rect = RectF(left, top, left + maskWidth, bottom)

                        outList.add(
                            RedactionBox(
                                rect = first8Rect,
                                type = RedactionType.BLACKOUT,
                                label = "Aadhaar: First 8 Digits (${digitsOnly.take(8)})",
                                entityType = EntityType.AADHAAR_FIRST_8
                            )
                        )
                    }
                }
            }
        }
    }
}
