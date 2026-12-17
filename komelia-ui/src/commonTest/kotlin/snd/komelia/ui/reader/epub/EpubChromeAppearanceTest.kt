package snd.komelia.ui.reader.epub

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EpubChromeAppearanceTest {
    @Test fun oldAppearancePayloadsKeepTheStandardToolbar() {
        val oldAppearance = Json.decodeFromString<EpubChromeAppearance>("{}")
        assertFalse(oldAppearance.isMacOS)
        assertFalse(oldAppearance.isAndroid)
        assertTrue(oldAppearance.imeBottomDp == 0)
    }

    @Test fun macAppearanceIncludesTheOptionalHostFlag() {
        val json = Json.encodeToString(EpubChromeAppearance(isMacOS = true))
        assertTrue(Json.parseToJsonElement(json).jsonObject.getValue("isMacOS").jsonPrimitive.boolean)
    }

    @Test fun androidAppearanceIncludesTheOptionalHostFlag() {
        val json = Json.encodeToString(EpubChromeAppearance(isAndroid = true, safeTopDp = 32, safeBottomDp = 16))
        val parsed = Json.parseToJsonElement(json).jsonObject
        assertTrue(parsed.getValue("isAndroid").jsonPrimitive.boolean)
        assertTrue(parsed.getValue("safeTopDp").jsonPrimitive.content == "32")
        assertTrue(parsed.getValue("safeBottomDp").jsonPrimitive.content == "16")
    }

    @Test fun androidAppearanceIncludesImeBottomInset() {
        val json = Json.encodeToString(
            EpubChromeAppearance(isAndroid = true, safeTopDp = 32, safeBottomDp = 16, imeBottomDp = 312),
        )
        val parsed = Json.parseToJsonElement(json).jsonObject
        assertTrue(parsed.getValue("imeBottomDp").jsonPrimitive.content == "312")
    }
}
