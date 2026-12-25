package com.moodtools.safetyplan

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.moodtools.safetyplan.core.crisis.CountrySources
import com.moodtools.safetyplan.core.crisis.CrisisFile
import com.moodtools.safetyplan.core.crisis.CrisisResolver
import com.moodtools.safetyplan.core.plan.Plan
import com.moodtools.safetyplan.core.plan.PlanItem
import com.moodtools.safetyplan.core.plan.PlanSection
import com.moodtools.safetyplan.ui.share.Paper
import com.moodtools.safetyplan.ui.share.PlanDocument
import com.moodtools.safetyplan.ui.share.PlanPdf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.Instant
import java.util.Locale

/**
 * The PDF with a real phone's fonts, in one language per script. Reads and writes no plan; the files stay in
 * `cache/pdf-test/` to be looked at. Run it with `adb shell am instrument`, not `connectedAndroidTest`: that
 * removes the app, and its data, afterwards.
 */
@RunWith(AndroidJUnit4::class)
class PlanPdfDeviceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun localized(language: String): Context =
        context.createConfigurationContext(Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag(language)) })

    private fun document(language: String, country: String, repeats: Int): PlanDocument {
        val words = SAMPLES.getValue(language)
        val lines = List(repeats) { words }.flatten()
        val items = PlanSection.entries.filter { it != PlanSection.PLACES }
            .flatMap { section -> lines.map { PlanItem(section, it, if (section == PlanSection.CONTACTS) "+44 20 7946 0100" else null) } }
        val plan = Plan(items, "Written in English 🙂\n" + words.first(), Instant.parse("2026-12-24T17:00:00Z"))
        val data = checkNotNull(CrisisFile.read(context.assets.open(AppGraph.CRISIS_ASSET).use { it.readBytes() }))
        val nowhere = object : CountrySources {
            override fun regions() = emptyList<String>()
            override fun languages() = listOf(language)
        }
        return PlanDocument.of(localized(language), plan, CrisisResolver.resolve(data, country, nowhere))
    }

    private fun check(name: String, context: Context, document: PlanDocument, paper: Paper, pages: IntRange) {
        val file = File(context.cacheDir, "pdf-test/$name.pdf").apply { parentFile?.mkdirs() }
        file.outputStream().use { PlanPdf(context, document, paper).writeTo(it) }
        PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)).use { pdf ->
            assertTrue("$name has ${pdf.pageCount} pages", pdf.pageCount in pages)
            for (index in 0 until pdf.pageCount) pdf.openPage(index).use { page ->
                assertEquals(paper.width to paper.height, page.width to page.height)
                val picture = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
                page.render(picture, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                val ink = IntArray(page.width * page.height).also { picture.getPixels(it, 0, page.width, 0, 0, page.width, page.height) }.count { it != Color.WHITE }
                assertTrue("$name page ${index + 1} is empty", ink > 500)
            }
        }
    }

    @Test fun everyScript() {
        for ((language, country) in listOf("ar" to "EG", "iw" to "IL", "hi" to "IN", "th" to "TH", "zh-Hans" to "CN", "ta" to "IN", "ja" to "JP", "am" to "ET", "ru" to "RU")) {
            check(language, localized(language), document(language, country, 1), Paper.A4, 1..3)
        }
    }

    @Test fun manyPages() = check("long", localized("ar"), document("ar", "EG", 30), Paper.Letter, 5..60)

    @Test fun oneItemLongerThanAPage() {
        val plan = Plan(other = "A long note that goes on. ".repeat(600))
        val document = PlanDocument("Safety Plan", null, listOf(PlanDocument.Part("Other", listOf(plan.other), isList = false)), null, "", Locale.ENGLISH)
        check("note", context, document, Paper.A4, 3..12)
    }

    private companion object {
        val SAMPLES = mapOf(
            "ar" to listOf("السهر وأنا أستعيد خلافات قديمة", "المشي حول الحي مع سماعات الأذن ثم الاتصال بأختي مايا على الرقم 0100 إذا لم يساعدني ذلك"),
            "iw" to listOf("לא ישנה טוב", "לצאת להליכה עם אוזניות סביב השכונה, ואחר כך להתקשר אל Maya"),
            "hi" to listOf("ठीक से नींद न आना", "हेडफ़ोन लगाकर मोहल्ले का एक चक्कर लगाना और फिर अपनी बहन को फ़ोन करना"),
            "th" to listOf("นอนไม่หลับหลายคืน", "เดินรอบหมู่บ้านพร้อมใส่หูฟัง แล้วโทรหาพี่สาวถ้ายังรู้สึกไม่ดีขึ้นหลังจากนั้น"),
            "zh-Hans" to listOf("连续几天睡不着", "戴着耳机在小区里散步，如果还是觉得难受，就给姐姐打电话"),
            "ta" to listOf("தூக்கம் வராமல் இருப்பது", "காதணி ஒலிப்பான் அணிந்து நடைப்பயிற்சி செல்வது"),
            "ja" to listOf("何日も眠れない", "イヤホンをして近所を散歩する。それでもつらいときは姉に電話する"),
            "am" to listOf("እንቅልፍ ማጣት", "በሰፈር ውስጥ በእግር መሄድ"),
            "ru" to listOf("Не сплю несколько ночей", "Пройтись вокруг дома в наушниках, а потом позвонить сестре"),
        )
    }
}
