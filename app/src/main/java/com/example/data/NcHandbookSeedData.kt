package com.example.data

import com.example.data.local.QuestionEntity

object NcHandbookSeedData {
  val allQuestions: List<QuestionEntity> by lazy {
    SeedChapters1To4.questions + SeedChapters5To8.questions
  }
}
