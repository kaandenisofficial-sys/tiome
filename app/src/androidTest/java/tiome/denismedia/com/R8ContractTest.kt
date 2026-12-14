package tiome.denismedia.com

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.gson.Gson
import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.PeerConnectionFactory

/** Local fixtures only; never signs in or reads/writes live user data. */
@RunWith(AndroidJUnit4::class)
class R8ContractTest {
    private val gson = Gson()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun roundTrip(className: String, fixture: String, keys: Set<String>): String {
        val type = Class.forName(className)
        val input = JsonParser.parseString(fixture).asJsonObject
        val value = gson.fromJson(fixture, type)
        val output = gson.toJsonTree(value).asJsonObject
        keys.forEach { key ->
            assertTrue("Missing stable field $className.$key", output.has(key))
            assertEquals("Changed field $className.$key", input[key], output[key])
        }
        return output.toString()
    }

    @Test fun profileAndGpsWireFieldsSurviveMinification() {
        val json = roundTrip("tiome.denismedia.com.data.NativeProfile", """
            {"id":"r8-local-only","name":"QA","username":"qa-r8","age":25,"bio":"fixture",
             "images":["file:///local-fixture.jpg"],"interests":["Music"],"gender":"male",
             "interestedIn":"female","distanceKm":1.2,"location":{"lat":41.015137,"lng":28.97953,"accuracyMeters":4.0,"measuredAt":1700000000000},
             "email":"local-fixture@example.invalid","isPremium":false,"isDiscoveryHidden":false,
             "globalDiscoveryEnabled":false,"online":false,"updatedAt":1700000000000,"onboardingCompleted":true,"isFaceVerified":false}
        """.trimIndent(), setOf("id","name","username","age","images","gender","interestedIn","location","onboardingCompleted","isFaceVerified"))
        assertEquals(41.015137, JsonParser.parseString(json).asJsonObject["location"].asJsonObject["lat"].asDouble, 0.000001)
    }

    @Test fun chatAndInboxFieldsRemainCompatibleWithExistingCaches() {
        val message = """{"id":"m1","chatId":"c1","senderId":"a","receiverId":"b","senderName":"QA","senderPhoto":"","text":"hello","type":"text","mediaUrl":"","mediaPath":"","mediaContentType":"","timestamp":1700000000000,"read":true,"readAt":1700000000001,"deleted":false,"recalled":false,"replyToText":"","replyToSender":"","reactions":{"b":"❤️"},"deletedFor":[],"mediaViewCounts":{}}"""
        roundTrip("tiome.denismedia.com.data.NativeChatMessage", message, setOf("id","chatId","senderId","receiverId","text","timestamp","read","readAt","reactions","deletedFor"))
        val summary = roundTrip("tiome.denismedia.com.data.NativeChatSummary", """{"chatId":"c1","otherUserId":"b","otherName":"QA","otherPhoto":"","unreadCount":0,"lastMessage":$message}""", setOf("chatId","otherUserId","otherName","unreadCount"))
        assertEquals("m1", JsonParser.parseString(summary).asJsonObject["lastMessage"].asJsonObject["id"].asString)
        roundTrip("tiome.denismedia.com.data.NativeHiddenChat", """{"otherUserId":"b","messageId":"m1","timestamp":1700000000000}""", setOf("otherUserId","messageId","timestamp"))
    }

    @Test fun storiesAndFeedRetainTheirBackendKeys() {
        roundTrip("tiome.denismedia.com.data.NativeStory", """{"id":"s1","userId":"a","userName":"QA","userPhoto":"","mediaUrl":"file:///local.mp4","mediaPath":"local.mp4","mediaContentType":"video/mp4","type":"video","text":"","createdAt":1700000000000,"expiresAt":1700086400000,"viewCount":2,"likeCount":1,"liked":true}""", setOf("id","userId","mediaUrl","expiresAt","viewCount","liked"))
        roundTrip("tiome.denismedia.com.data.NativeFeedPost", """{"id":"p1","ownerUid":"a","authorName":"QA","authorUsername":"qa","authorPhoto":"","text":"hello","type":"text","mediaUrl":"","mediaPath":"","contentType":"","durationMs":0,"createdAt":1700000000000,"version":1,"likeCount":2,"liked":true}""", setOf("id","ownerUid","text","type","createdAt","version","likeCount","liked"))
        roundTrip("tiome.denismedia.com.data.NativeFeedUpload", """{"id":"u1","url":"file:///local.mp4","type":"video"}""", setOf("id","url","type"))
    }

    @Test fun interactionsAndBlockedUsersDeserializeInFullMode() {
        roundTrip("tiome.denismedia.com.data.NativeInteractions", """{"likedYou":[],"matches":[],"likedProfiles":[],"passedProfiles":[]}""", setOf("likedYou","matches","likedProfiles","passedProfiles"))
        roundTrip("tiome.denismedia.com.data.NativeBlock", """{"id":"block1","toId":"b","toName":"QA","toPhoto":"","timestamp":1700000000000}""", setOf("id","toId","toName","timestamp"))
        val type = object : TypeToken<List<Map<String, String>>>() {}.type
        val result: List<Map<String, String>> = gson.fromJson("""[{"id":"b","name":"QA"}]""", type)
        assertEquals("b", result.single()["id"])
    }

    @Test fun translationSettingsAndEnumNamesStayCompatible() {
        roundTrip("tiome.denismedia.com.NativeTranslationSettings", """{"enabled":true,"display":"OriginalFirst","showSecondary":true}""", setOf("enabled","display","showSecondary"))
        roundTrip("tiome.denismedia.com.NativeMessageTranslation", """{"messageId":"m1","sourceHash":"local","sourceLanguage":"tr","targetLanguage":"en","translatedText":"hello","sameLanguage":false}""", setOf("messageId","sourceHash","sourceLanguage","targetLanguage","translatedText","sameLanguage"))
    }

    @Test fun everyPackagedLanguageCatalogCanBeRead() {
        // catalog.json is the language metadata index, not a translation map.
        val files = context.assets.list("i18n").orEmpty().filter { it.endsWith(".json") && it != "catalog.json" }
        assertTrue(files.size >= 70)
        files.forEach { file ->
            context.assets.open("i18n/$file").bufferedReader().use { reader ->
                val type = object : TypeToken<Map<String, String>>() {}.type
                val catalog: Map<String, String> = gson.fromJson(reader, type)
                assertTrue("Empty locale $file", catalog.isNotEmpty())
                assertTrue("Missing navigation in $file", catalog.containsKey("Keşfet"))
                val premiumHeading = catalog["Sohbete devam etmek ister misin?"]
                assertFalse("Missing Premium heading in $file", premiumHeading.isNullOrBlank())
                if (!file.startsWith("en")) assertNotEquals("English Premium fallback in $file", "Want to keep the conversation going?", premiumHeading)
                assertTrue("Missing Premium count placeholder in $file", catalog["Günlük ücretsiz: {{count}}"]?.contains("{{count}}") == true)
            }
        }
    }

    @Test fun webRtcJniAndVideoCodecFactoriesInitialize() {
        PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(context).createInitializationOptions())
        val egl = EglBase.create()
        try {
            val encoder = DefaultVideoEncoderFactory(egl.eglBaseContext, true, true)
            val decoder = DefaultVideoDecoderFactory(egl.eglBaseContext)
            assertTrue(encoder.supportedCodecs.isNotEmpty())
            assertTrue(decoder.supportedCodecs.isNotEmpty())
            val factory = PeerConnectionFactory.builder().setVideoEncoderFactory(encoder).setVideoDecoderFactory(decoder).createPeerConnectionFactory()
            try {
                val source = factory.createVideoSource(false)
                try { val track = factory.createVideoTrack("r8-local-only", source); track.dispose() }
                finally { source.dispose() }
            } finally { factory.dispose() }
        } finally { egl.release() }
    }

    @Test fun premiumDailyQuotaAndPriceContractsSurviveR8() {
        val usage = tiome.denismedia.com.data.NativeDailyUsage.fromJson(JsonParser.parseString("""
            {"day":"2026-10-06","serverNow":1000,"resetsAt":2000,"premium":false,"storyOwner":"author","remaining":{"calls":0,"discovery":0,"quickVideo":0,"messages":0,"stories":0,"posts":0}}
        """).asJsonObject).copy(receivedAt = 500)
        tiome.denismedia.com.data.NativeDailyFeature.entries.forEach { feature ->
            assertTrue(usage.exhausted(feature, 600))
            assertFalse(usage.copy(premium = true).exhausted(feature, 600))
            assertFalse(usage.exhausted(feature, 1500))
        }
        assertEquals(listOf(1, 5, 1, 5, 1, 3), tiome.denismedia.com.data.NativeDailyFeature.entries.map { it.freeLimit })
        val price = NativePremiumPlan("monthly", "$4.99", 4_990_000, "USD", "P1M")
        assertTrue(price.available)
        assertFalse(price.copy(formattedPrice = "").available)
        assertTrue(nativePremiumPlanMatches(price, price))
        assertFalse(nativePremiumPlanMatches(price, price.copy(priceMicros = 5_000_000)))
    }
}
