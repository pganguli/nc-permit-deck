package com.example

import com.example.data.bank.QuestionBank
import com.example.data.bank.QuestionBanks
import com.example.model.TrafficSignType
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class QuestionBankTest {
  @Test
  fun everyBundledBank_parsesValidatesAndMatchesItsFileName() {
    val files = File("src/main/assets/banks").listFiles { f -> f.extension == "json" }.orEmpty()
    assertTrue("No bundled banks found", files.isNotEmpty())
    files.forEach { file ->
      val bank = QuestionBanks.parse(file.readText()) // throws with every problem listed
      assertEquals("${file.name} declares a different id", file.nameWithoutExtension, bank.id)
    }
  }

  @Test
  fun storedIds_areNamespacedByBank() {
    val entities = NC.toEntities()
    assertTrue(entities.all { it.id.startsWith("us-nc/") && it.bankId == "us-nc" })
    assertEquals("us-nc/lic_01", NC.storedId("lic_01"))
  }

  @Test
  fun validate_reportsEachProblem() {
    val q = NC.questions.first()
    val broken =
      NC.copy(
        id = "Bad Id",
        signs = NC.signs + ("NOT_A_SIGN" to NC.signs.values.first()),
        questions =
          listOf(
            q,
            q, // duplicate id
            q.copy(id = "x1", category = "nope"),
            q.copy(id = "x2", answer = 4),
            q.copy(id = "x3", options = q.options.take(3)),
            q.copy(id = "x4", options = List(4) { "same" }),
            q.copy(id = "x5", explanation = " "),
            q.copy(id = "x 6"),
          ),
      )
    val problems = broken.validate()
    listOf(
        "Bank id \"Bad Id\"",
        "Duplicate question id \"${q.id}\"",
        "\"x1\": unknown category",
        "\"x2\": answer index 4",
        "\"x3\": needs exactly 4 options",
        "\"x4\": options must be distinct",
        "\"x5\": has an empty field",
        "\"x 6\": id must be",
        "Unknown sign \"NOT_A_SIGN\"",
        "has no questions", // most categories lost their questions
      )
      .forEach { expected ->
        assertTrue("Missing \"$expected\" in:\n${problems.joinToString("\n")}", problems.any { expected in it })
      }
  }

  @Test
  fun parse_rejectsInvalidBanksAndToleratesUnknownKeys() {
    val text = File("src/main/assets/banks/us-nc.json").readText()
    // Forward compatibility: extra keys (like "$schema") are ignored.
    QuestionBanks.parse(text.replaceFirst("{", "{\"futureField\": 1,"))
    try {
      QuestionBanks.parse(text.replaceFirst("\"formatVersion\": 1", "\"formatVersion\": 99"))
      fail("Expected an unsupported formatVersion to be rejected")
    } catch (e: IllegalArgumentException) {
      assertTrue(e.message!!.contains("formatVersion 99"))
    }
  }

  @Test
  fun jsonSchema_listsExactlyTheSignsTheAppCanDraw() {
    val schema = Json.parseToJsonElement(File("../docs/question-bank.schema.json").readText()).jsonObject
    val signs =
      schema.getValue("\$defs").jsonObject.getValue("signType").jsonObject.getValue("enum").jsonArray
        .map { it.jsonPrimitive.content }
    assertEquals(TrafficSignType.entries.map { it.name }, signs)
  }

  @Test
  fun signsTestRules_requireARealCategory() {
    val bank: QuestionBank =
      NC.copy(exam = NC.exam.copy(signsTest = NC.exam.signsTest!!.copy(category = "missing")))
    assertTrue(bank.validate().any { "signsTest.category" in it })
  }
}
