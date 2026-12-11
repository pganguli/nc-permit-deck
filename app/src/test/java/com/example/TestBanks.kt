package com.example

import com.example.data.bank.QuestionBank
import com.example.data.bank.QuestionBanks
import java.io.File

/** The bundled North Carolina bank, read straight from assets (unit tests run in the module dir). */
val NC: QuestionBank by lazy {
  QuestionBanks.parse(File("src/main/assets/banks/${QuestionBanks.DEFAULT_BANK_ID}.json").readText())
}

/** The NC bank's questions as stored in the database. */
val NC_QUESTIONS by lazy { NC.toEntities() }
