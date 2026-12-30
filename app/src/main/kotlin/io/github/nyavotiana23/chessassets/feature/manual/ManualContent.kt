package io.github.nyavotiana23.chessassets.feature.manual

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.nyavotiana23.chessassets.core.model.DispatcherProvider
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The manual of one language (ARCHITECTURE §9): `assets/manual/<language>/<chapter>.json`. */
@Serializable
data class Chapter(val id: String, val title: String, val lessons: List<Lesson>)

@Serializable
data class Lesson(val id: String, val title: String, val blocks: List<Block>) {
    val exercises: List<Block.Exercise> get() = blocks.filterIsInstance<Block.Exercise>()
}

@Serializable
sealed interface Block {
    /** Paragraphs separated by blank lines, `**bold**`. */
    @Serializable
    @SerialName("text")
    data class Text(val text: String) : Block

    @Serializable
    @SerialName("diagram")
    data class Diagram(
        val fen: String,
        val caption: String? = null,
        /** "e2e4". */
        val arrows: List<String> = emptyList(),
        val highlights: List<String> = emptyList(),
        /** UCI moves to step through from [fen]. */
        val steps: List<String> = emptyList(),
        val flip: Boolean = false,
    ) : Block

    @Serializable
    @SerialName("exercise")
    data class Exercise(
        val id: String,
        val fen: String,
        val prompt: String,
        /** Any of these first moves is right. */
        val solutions: List<String>,
        /** Mate in one. */
        val mate: Boolean = false,
    ) : Block
}

val CHAPTER_IDS = listOf("rules", "tactics", "checkmates", "tournaments")

/** Reads the bundled lessons; [read] returns the text of an asset. */
class ManualContent(private val dispatchers: DispatcherProvider, private val read: (String) -> String) {
    private val cache = mutableMapOf<String, List<Chapter>>()

    /** [language] is an ISO code; anything but French falls back to English. */
    suspend fun chapters(language: String): List<Chapter> = withContext(dispatchers.io) {
        val folder = if (language == "fr") "fr" else "en"
        synchronized(cache) {
            cache.getOrPut(folder) {
                CHAPTER_IDS.map { Json.decodeFromString<Chapter>(read("manual/$folder/$it.json")) }
            }
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
object ManualModule {
    @Provides
    fun manualContent(@ApplicationContext context: Context, dispatchers: DispatcherProvider) =
        ManualContent(dispatchers) { path -> context.assets.open(path).use { it.readBytes().decodeToString() } }
}
