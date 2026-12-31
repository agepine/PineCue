package cn.songge.prompt.probe

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.*
import org.junit.Test

class DistributionTest {
    private fun notice(name: String) = File("src/main/assets/licenses/$name.txt").readText()

    @Test fun modelAndRuntimeLicensesTravelWithTheApp() {
        val models = notice("models")
        for (item in listOf("BAAI/bge-small-zh-v1.5", "Copyright (c) 2022 staoxiao",
                "Permission is hereby granted", "Zipformer", "Apache License", "Redistribution."))
            assertTrue(item, models.contains(item))
        assertFalse(models.contains("Xenova"))
        val runtime = notice("engines")
        assertTrue(runtime.contains("Microsoft Corporation") && runtime.contains("JetBrains"))
        assertTrue(notice("speech").contains("openfst"))
        for (item in listOf("ort-static", "ort-android"))
            assertTrue(notice(item).contains("THIRD PARTY SOFTWARE NOTICES"))
    }

    @Test fun offlineGplMatchesRepositoryLicense() {
        val license = notice("gpl-3.0")
        assertEquals(File("../LICENSE").readText().replace("\r\n", "\n"), license.replace("\r\n", "\n"))
        assertTrue(license.contains("Version 3, 29 June 2007"))
        assertTrue(license.contains("END OF TERMS AND CONDITIONS"))
    }

    @Test fun offlinePermissionAndAccessibilityLimits() {
        val xml = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        val permissions = xml.parse(File("src/main/AndroidManifest.xml")).getElementsByTagName("uses-permission")
        val names = (0 until permissions.length).map { permissions.item(it).attributes.getNamedItem("android:name").nodeValue }
        assertEquals(setOf("RECORD_AUDIO", "FOREGROUND_SERVICE", "FOREGROUND_SERVICE_MICROPHONE",
            "SYSTEM_ALERT_WINDOW").map { "android.permission.$it" }.toSet(), names.toSet())
        val access = xml.parse(File("src/main/res/xml/prompt_accessibility.xml")).documentElement
        assertEquals("false", access.getAttribute("android:canRetrieveWindowContent"))
        assertEquals("false", access.getAttribute("android:canPerformGestures"))
    }
}
