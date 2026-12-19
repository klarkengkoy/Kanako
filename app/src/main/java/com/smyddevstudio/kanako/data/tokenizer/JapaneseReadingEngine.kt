package com.smyddevstudio.kanako.data.tokenizer

import android.content.Context
import com.worksap.nlp.sudachi.Config
import com.worksap.nlp.sudachi.Dictionary
import com.worksap.nlp.sudachi.Tokenizer as SudachiTokenizer

internal data class JapaneseToken(
    val surface: String,
    val position: Int,
    val reading: String?,
    val partOfSpeech: List<String>
) {
    val partOfSpeechLevel1: String get() = partOfSpeech.firstOrNull().orEmpty()
    val isNumber: Boolean get() = "数詞" in partOfSpeech || "数" in partOfSpeech
    val isPersonName: Boolean get() = "人名" in partOfSpeech
}

internal fun interface JapaneseReadingEngine {
    fun tokenize(text: String): List<JapaneseToken>
}

internal class SudachiReadingEngine(dictionary: Dictionary) : JapaneseReadingEngine {
    // Dictionary is shared for the process lifetime; tokenizers have mutable state per worker.
    private val workers = ThreadLocal.withInitial { dictionary.tokenizer() }

    override fun tokenize(text: String): List<JapaneseToken> =
        requireNotNull(workers.get()).tokenize(SudachiTokenizer.SplitMode.C, text).mapNotNull {
            // Normalization expansions can yield zero-length original spans. Do not annotate them.
            val begin = it.begin().coerceIn(0, text.length)
            val end = it.end().coerceIn(begin, text.length)
            if (begin == end) null
            else JapaneseToken(text.substring(begin, end), begin, it.readingForm(), it.partOfSpeech().toList())
        }
}

internal object ActiveJapaneseReadingEngine {
    private var applicationContext: Context? = null
    @Volatile private var ready = false

    val isReady: Boolean get() = ready

    fun initialize(context: Context) {
        applicationContext = context.applicationContext
    }

    fun warmUp(context: Context) {
        initialize(context)
        engine
    }

    // Resolving the engine is deferred until the first worker actually requests tokenization.
    val engine: JapaneseReadingEngine by lazy {
        val context = checkNotNull(applicationContext) { "Reader application is not initialized" }
        val dictionary = SudachiDictionaryFile.prepare(context)
        val loaded = try {
            Dictionary.load(Config.defaultConfig().systemDictionary(dictionary.toPath()))
        } catch (_: Exception) {
            val repaired = SudachiDictionaryFile.prepare(context, forceVerify = true)
            Dictionary.load(Config.defaultConfig().systemDictionary(repaired.toPath()))
        }
        ready = true
        SudachiReadingEngine(loaded)
    }
}
