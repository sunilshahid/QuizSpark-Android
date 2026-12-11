package com.sunilshahid.quizspark.data

data class Learner(
    val id: Int,
    val name: String,
    val username: String,
    val age: Int,
    val gender: String,
    val sessionToken: String,
    val currentStreak: Int,
    val bestStreak: Int
)

data class AdminUser(
    val id: Int,
    val name: String,
    val email: String,
    val isSuperAdmin: Boolean,
    val canUpload: Boolean,
    val canManageBank: Boolean,
    val canCreateTests: Boolean,
    val canViewTestResults: Boolean,
    val canViewData: Boolean,
    val canCreateAdmin: Boolean
)

data class McqItem(
    val id: Int = 0,
    val book: String = "",
    val unit: String = "",
    val chapter: String = "",
    val unitTopic: String = "",
    val questionText: String = "",
    val optionA: String = "",
    val optionB: String = "",
    val optionC: String = "",
    val optionD: String = "",
    val correctOption: String = "",
    val explanation: String = "",
    val tags: List<String> = emptyList()
)

data class PracticeAnswerResult(
    val isCorrect: Boolean,
    val correctOption: String,
    val explanation: String,
    val currentStreak: Int,
    val bestStreak: Int
)

data class SessionReviewItem(
    val mcq: McqItem,
    val selectedOption: String,
    val isCorrect: Boolean,
    val correctOption: String,
    val explanation: String
)

data class ChapterBreakdownItem(
    val chapter: String,
    val total: Int,
    val right: Int,
    val accuracy: Int
)

data class SessionResult(
    val mode: String, // "practice" | "test"
    val title: String = "",
    val totalQuestions: Int,
    val correctCount: Int,
    val wrongCount: Int,
    val accuracy: Int,
    val bestStreakInSession: Int,
    val timeTakenSec: Int,
    val chapterBreakdown: List<ChapterBreakdownItem>,
    val review: List<SessionReviewItem>
)

data class PublishedTest(
    val id: Int,
    val title: String,
    val description: String,
    val book: String,
    val unit: String,
    val chapter: String,
    val unitTopic: String,
    val tags: List<String> = emptyList(),
    val questionCount: Int,
    val timeLimitMin: Int,
    val isActive: Boolean,
    val attempted: Boolean = false,
    val score: Int = 0,
    val total: Int = 0,
    val accuracy: Int = 0
)

data class PublishedTestsResponse(
    val tests: List<PublishedTest> = emptyList(),
    val pendingCount: Int = 0
)

data class MetaData(
    val totalMcqs: Int = 0,
    val books: List<String> = emptyList(),
    val units: List<String> = emptyList(),
    val chapters: List<String> = emptyList(),
    val topics: List<String> = emptyList(),
    val tags: List<String> = listOf("Past Paper", "General", "Book Question")
)

data class ChapterStat(
    val chapter: String,
    val total: Int,
    val correct: Int,
    val accuracy: Int
)

data class WeakTopicStat(
    val chapter: String,
    val topic: String,
    val attempted: Int,
    val wrongCount: Int,
    val accuracy: Int
)

data class RecentTestItem(
    val id: Int,
    val title: String,
    val tagFilter: String,
    val correctCount: Int,
    val totalQuestions: Int,
    val accuracy: Int,
    val completedAt: String
)

data class AttemptHistoryItem(
    val attemptId: Int,
    val chapter: String,
    val unitTopic: String,
    val questionText: String,
    val selectedOption: String,
    val correctOption: String,
    val isCorrect: Boolean,
    val explanation: String
)

data class ProgressData(
    val totalAnswered: Int,
    val totalCorrect: Int,
    val wrongCount: Int,
    val accuracy: Int,
    val currentStreak: Int,
    val bestStreak: Int,
    val testsCompleted: Int = 0,
    val chapters: List<ChapterStat> = emptyList(),
    val weakTopics: List<WeakTopicStat> = emptyList(),
    val recentTests: List<RecentTestItem> = emptyList(),
    val attempts: List<AttemptHistoryItem> = emptyList()
)

data class AiModelItem(
    val id: Int,
    val modelId: String,
    val displayName: String,
    val isDefault: Boolean
)

data class AiChatMessage(
    val role: String,
    val text: String,
    val model: String = "",
    val fileNames: List<String> = emptyList()
)

data class SupportRequestItem(
    val id: Int,
    val username: String,
    val learnerName: String,
    val requestType: String,
    val message: String,
    val status: String,
    val adminNote: String,
    val createdAt: String
)
