package com.cyz.scialmanac.ui.screen.today

internal data class QuestionPick(val question: String, val answer: String?)

// Both picker tabs use the same local cache key as FortuneEngine.askFortune.
// Selecting a suggestion never starts an AI request.
internal fun pickQuestion(
    raw: String,
    day: String,
    profile: String,
    cached: (String, String) -> String?,
): QuestionPick {
    val question = raw.trim()
    val answer = if (question.isEmpty()) null else cached(day, profile + question)
    return QuestionPick(question, answer?.takeIf { it.isNotBlank() })
}
