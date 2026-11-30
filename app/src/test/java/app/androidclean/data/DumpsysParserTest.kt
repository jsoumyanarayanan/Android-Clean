package app.androidclean.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DumpsysParserTest {

    private val sample = """
Packages:
  Package [com.example.game] (1a2b3c):
    appId=10234
    codePath=/data/app/~~abc==/com.example.game-xyz==
    versionName=2.4.1
    flags=[ HAS_CODE ALLOW_CLEAR_USER_DATA ]
    installerPackageName=com.android.vending
    requested permissions:
      android.permission.INTERNET
      com.google.android.gms.permission.AD_ID
      android.permission.ACCESS_ADSERVICES_TOPICS
      android.permission.READ_SMS: restricted=true
    install permissions:
      android.permission.INTERNET: granted=true
    User 0: ceDataInode=1 installed=true hidden=false suspended=false stopped=false notLaunched=false enabled=0 instant=false virtual=false
      runtime permissions:
        android.permission.READ_SMS: granted=true, flags=[ USER_SET ]
        android.permission.CAMERA: granted=false, flags=[ ]
    User 10: ceDataInode=2 installed=true enabled=0
      runtime permissions:
        android.permission.CAMERA: granted=true, flags=[ ]
  Package [com.vendor.bloat] (4d5e):
    codePath=/system/app/Bloat
    flags=[ SYSTEM HAS_CODE ]
    installerPackageName=null
    User 0: ceDataInode=0 installed=false hidden=false enabled=3

Hidden system packages:
  Package [com.hidden.one] (99):
    codePath=/system/app/Hidden
""".trimIndent()

    @Test fun parsesPackages() {
        val m = DumpsysParser.parsePackages(sample)
        assertEquals(setOf("com.example.game", "com.vendor.bloat"), m.keys)
        val g = m.getValue("com.example.game")
        assertEquals("2.4.1", g.versionName)
        assertEquals("com.android.vending", g.installer)
        assertTrue("android.permission.ACCESS_ADSERVICES_TOPICS" in g.requested)
        assertTrue("android.permission.READ_SMS" in g.granted)
        assertFalse("android.permission.CAMERA" in g.granted) // only granted for user 10
        assertTrue(g.installed)
        val b = m.getValue("com.vendor.bloat")
        assertTrue("SYSTEM" in b.flags)
        assertFalse(b.installed)
        assertEquals(3, b.enabled)
        assertEquals(null, b.installer)
    }

    @Test fun classifiesAdsAndRisk() {
        val g = DumpsysParser.parsePackages(sample).getValue("com.example.game")
        val app = Classifier.classify(
            g, null, setOf("com.applovin.adview.AppLovinFullscreenActivity"),
            Classifier.SpecialAccess(), null,
        )
        assertEquals(AdLevel.ADS, app.adLevel)
        assertTrue(app.adSdks.contains("AppLovin"))
        assertEquals(Verdict.USER_APP, app.verdict)
        assertTrue(app.riskScore >= 3)
    }

    @Test fun components() {
        val c = DumpsysParser.parseComponents("  com.foo/.Init: x\n  12ab com.bar/com.bar.Svc filter 3")
        assertEquals(setOf("com.foo.Init"), c["com.foo"])
        assertEquals(setOf("com.bar.Svc"), c["com.bar"])
    }

    @Test fun prettify() {
        assertEquals("Super Notes", KnownNames.prettify("com.example.super_notes"))
        assertEquals("YouTube", KnownNames.prettify("com.google.android.youtube"))
    }
}
