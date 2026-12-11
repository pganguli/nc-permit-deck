package com.example.data.bank

import android.content.Context
import kotlinx.serialization.json.Json

/** Loads and validates question banks bundled under assets/banks/. */
object QuestionBanks {
  const val DEFAULT_BANK_ID = "us-nc"
  private const val ASSET_DIR = "banks"

  private val json = Json { ignoreUnknownKeys = true }

  @Volatile private var cached: QuestionBank? = null

  /** Parses a bank and rejects it if [QuestionBank.validate] finds problems. */
  fun parse(text: String): QuestionBank {
    val bank = json.decodeFromString(QuestionBank.serializer(), text)
    val problems = bank.validate()
    require(problems.isEmpty()) {
      "Question bank \"${bank.id}\" is invalid:\n" + problems.joinToString("\n")
    }
    return bank
  }

  /** Ids of every bundled bank. */
  fun bundledIds(context: Context): List<String> =
    context.assets.list(ASSET_DIR).orEmpty().filter { it.endsWith(".json") }.map { it.removeSuffix(".json") }

  /** Loads a bundled bank, caching the most recent one for the life of the process. */
  fun load(context: Context, id: String = DEFAULT_BANK_ID): QuestionBank {
    cached?.takeIf { it.id == id }?.let { return it }
    return synchronized(this) {
      cached?.takeIf { it.id == id }
        ?: context.assets
          .open("$ASSET_DIR/$id.json")
          .bufferedReader()
          .use { parse(it.readText()) }
          .also { require(it.id == id) { "banks/$id.json declares id \"${it.id}\"" } }
          .also { cached = it }
    }
  }
}
