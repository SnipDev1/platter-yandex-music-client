package com.platter.music.data.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RztClientTest {

    @Test
    fun `normalizeQuery removes feat annotations and punctuation`() {
        assertEquals(
            "oxxxymiron кто убил марка",
            RztClient.normalizeQuery("Oxxxymiron (feat. Кто-то) — Кто убил Марка?! [Remix]"),
        )
    }

    @Test
    fun `detectSmartCaptcha recognizes yandex captcha header redirect 307 ycch and 403`() {
        assertTrue(RztClient.detectSmartCaptcha(302, "https://risazatvorchestvo.com/tmgrdfrend/showcaptcha", null, ""))
        assertTrue(RztClient.detectSmartCaptcha(307, "https://risazatvorchestvo.com/search?q=x&_ycch=2", null, ""))
        assertTrue(RztClient.detectSmartCaptcha(200, "https://risazatvorchestvo.com/release/x?_ycch=2", null, ""))
        assertTrue(RztClient.detectSmartCaptcha(200, "https://risazatvorchestvo.com/", "captcha", ""))
        assertTrue(RztClient.detectSmartCaptcha(403, "https://risazatvorchestvo.com/", null, ""))
        assertTrue(RztClient.detectSmartCaptcha(200, "https://risazatvorchestvo.com/", null, "<div id='smartcaptcha'></div>"))
        assertFalse(RztClient.detectSmartCaptcha(200, "https://risazatvorchestvo.com/release/123", null, "<html><body>OK</body></html>"))
    }

    @Test
    fun `slugifyForRzt and buildDirectReleaseUrls match RZT album release URLs`() {
        assertEquals("dlya-lyudey", RztClient.slugifyForRzt("для людей"))
        assertEquals("rudolf-strausov", RztClient.slugifyForRzt("Рудольф Страусов"))
        val urls = RztClient.buildDirectReleaseUrls("Рудольф Страусов", "для людей")
        assertTrue(urls.contains("https://risazatvorchestvo.com/release/dlya-lyudey-rudolf-strausov"))
    }

    @Test
    fun `findCandidateUrlFromHtml and parseReleaseFromHtml resolve release without __NEXT_DATA__`() {
        val searchHtml = """
            <html><body>
              <a href="/release/dlya-lyudey-rudolf-strausov">Рудольф Страусов - для людей</a>
            </body></html>
        """.trimIndent()
        assertEquals(
            "https://risazatvorchestvo.com/release/dlya-lyudey-rudolf-strausov",
            RztClient.findCandidateUrlFromHtml(searchHtml, "Рудольф Страусов", "для людей"),
        )

        val releaseHtml = """
            <html>
              <head>
                <title>Рудольф Страусов — для людей | Риса за Творчество</title>
                <meta property="og:title" content="Рудольф Страусов — для людей" />
              </head>
              <body>
                <script>self.__next_f.push([1,"{\"totalScore\":80,\"flomasterScore\":81,\"communityScore\":79}"])</script>
              </body>
            </html>
        """.trimIndent()
        val parsed = RztClient.parseReleaseFromHtml(
            releaseHtml,
            "https://risazatvorchestvo.com/release/dlya-lyudey-rudolf-strausov",
            fallbackArtist = "Рудольф Страусов",
            fallbackTitle = "для людей",
        )
        assertNotNull(parsed)
        assertEquals("Рудольф Страусов", parsed!!.artist)
        assertEquals("для людей", parsed.title)
        assertEquals(80, parsed.totalScore)
        assertEquals(81, parsed.flomasterScore)
        assertEquals(79, parsed.communityScore)
    }

    @Test
    fun `extractNextDataJson and parseReleaseFromJson extract scores criteria and reviews`() {
        val html = """
            <html><head>
            <script id="__NEXT_DATA__" type="application/json">
            {
              "props": {
                "pageProps": {
                  "release": {
                    "id": "rel-42",
                    "title": "ГОРГОРОД",
                    "artist": {"name": "Oxxxymiron"},
                    "slug": "gorgorod",
                    "totalScore": 84,
                    "flomasterScore": 85,
                    "communityScore": 83,
                    "scores": {
                      "rhymes": 10,
                      "structure": 9,
                      "realization": 9,
                      "charisma": 10,
                      "atmosphere": 5
                    },
                    "reviews": [
                      {"author": {"name": "Рецензент"}, "score": 86, "date": "2026-01-10", "text": "Сильный концепт"}
                    ]
                  }
                }
              }
            }
            </script>
            </head><body></body></html>
        """.trimIndent()

        val root = RztClient.extractNextDataJson(html)
        assertNotNull(root)
        val parsed = RztClient.parseReleaseFromJson(root!!, "https://risazatvorchestvo.com")
        assertNotNull(parsed)
        assertEquals("ГОРГОРОД", parsed!!.title)
        assertEquals("Oxxxymiron", parsed.artist)
        assertEquals(84, parsed.totalScore)
        assertEquals(85, parsed.flomasterScore)
        assertEquals(83, parsed.communityScore)
        assertEquals(5, parsed.criteria.size)
        assertEquals(1, parsed.reviews.size)
        assertEquals("Рецензент", parsed.reviews.first().author)
        assertEquals("https://risazatvorchestvo.com/release/gorgorod", parsed.url)
    }

    @Test
    fun `parseBackendResponse maps found album match and captcha required states`() {
        val foundJson = """
            {
              "status": "found",
              "match_type": "album",
              "search_url": "https://risazatvorchestvo.com/search?q=test",
              "release": {
                "title": "Test Album",
                "artist": "Artist",
                "url": "https://risazatvorchestvo.com/release/test",
                "total_score": 78
              }
            }
        """.trimIndent()
        val found = RztClient.parseBackendResponse(foundJson, "https://risazatvorchestvo.com")
        assertTrue(found is RztLookupState.Found)
        val cast = found as RztLookupState.Found
        assertEquals(RztMatchType.ALBUM, cast.matchType)
        assertEquals(78, cast.release.totalScore)

        val captchaJson = """{"status":"captcha_required","search_url":"https://risazatvorchestvo.com/search?q=x"}"""
        val captcha = RztClient.parseBackendResponse(captchaJson, "https://risazatvorchestvo.com")
        assertTrue(captcha is RztLookupState.CaptchaRequired)
    }
}
