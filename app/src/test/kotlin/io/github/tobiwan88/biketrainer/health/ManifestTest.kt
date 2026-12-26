package io.github.tobiwan88.biketrainer.health

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertContains
import org.w3c.dom.Element

class ManifestTest {
    /** Android hides apps not named here, and no test on the JVM can see that happen. */
    @Test
    fun `the manifest asks to see the Health Connect app`() {
        val manifest = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/AndroidManifest.xml"))
        val queries = manifest.getElementsByTagName("queries").item(0) as Element
        val packages = queries.getElementsByTagName("package")

        assertContains(
            (0 until packages.length).map { (packages.item(it) as Element).getAttribute("android:name") },
            "com.google.android.apps.healthdata",
        )
    }
}
