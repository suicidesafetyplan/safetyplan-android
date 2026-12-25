package com.moodtools.safetyplan.ui.guide

import android.content.res.Resources
import com.moodtools.safetyplan.R
import com.moodtools.safetyplan.core.plan.PlanSection
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/** One page of the Guide. [title] is its name in the list, [headline] the heading on the page. */
data class Article(val id: String, val title: String, val headline: String, val blocks: List<Block>)

/** What a page is made of, in order. */
sealed interface Block {
    data class Paragraph(val text: String) : Block
    data class Heading(val text: String) : Block
    data class Bullets(val items: List<String>) : Block
    data class Numbered(val items: List<String>) : Block
    data class Note(val text: String) : Block
    data class Link(val text: String, val url: String) : Block

    /** The person's own lines for a section. */
    data class OwnPlan(val section: PlanSection) : Block

    /** The button to the Crisis tab. */
    data object OpenCrisis : Block
}

/** The Guide in the language of the app, from the generated `raw/guide.json`. */
object Guide {
    fun load(resources: Resources): List<Article> = parse(resources.openRawResource(R.raw.guide).use { it.readBytes().decodeToString() })

    /** A block of a type this version doesn't know is left out. */
    internal fun parse(json: String): List<Article> =
        Json.parseToJsonElement(json).jsonObject.getValue("articles").jsonArray.map { it.jsonObject }.map { article ->
            Article(article.text("id"), article.text("title"), article.text("headline"), (article["blocks"] as JsonArray).mapNotNull { block(it.jsonObject) })
        }

    private fun block(json: JsonObject): Block? = when (json.text("type")) {
        "paragraph" -> Block.Paragraph(json.text("text"))
        "heading" -> Block.Heading(json.text("text"))
        "bullets" -> Block.Bullets(json.items())
        "numbered" -> Block.Numbered(json.items())
        "note" -> Block.Note(json.text("text"))
        "link" -> Block.Link(json.text("text"), json.text("url")).takeIf { it.url.startsWith("https://") }
        "planSection" -> PlanSection.of(json.text("section"))?.let(Block::OwnPlan)
        "openCrisis" -> Block.OpenCrisis
        else -> null
    }

    private fun JsonObject.text(key: String): String = get(key).string()
    private fun JsonObject.items(): List<String> = (get("items") as? JsonArray).orEmpty().map { it.string() }
    private fun JsonElement?.string(): String = (this as? JsonPrimitive)?.contentOrNull.orEmpty()
}
