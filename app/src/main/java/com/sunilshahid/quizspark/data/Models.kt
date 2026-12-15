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
    val canCreateAdmin: Boolean,
    val canUseAi: Boolean = false,
    val canUseBooklyLm: Boolean = false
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

data class FilterCombo(
    val book: String = "",
    val unit: String = "",
    val chapter: String = "",
    val unitTopic: String = "",
    val count: Int = 0
)

data class MetaData(
    val totalMcqs: Int = 0,
    val books: List<String> = emptyList(),
    val units: List<String> = emptyList(),
    val chapters: List<String> = emptyList(),
    val topics: List<String> = emptyList(),
    val tags: List<String> = listOf("Past Paper", "General", "Book Question"),
    val combinations: List<FilterCombo> = emptyList()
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

// --- Sparkly Student AI & Admin Portal Models ---

data class SparklyStatus(
    val configured: Boolean = true,
    val globalEnabled: Boolean = true,
    val status: String = "none", // "none" | "pending" | "approved" | "revoked"
    val requestNote: String = "",
    val dailyLimit: Int = 20,
    val usedToday: Int = 0,
    val remainingToday: Int = 20,
    val modelId: String = "",
    val suggestions: List<String> = emptyList()
)

data class SparklyChatSummary(
    val id: Int,
    val title: String,
    val updatedAt: String = ""
)

data class SparklyAttachment(
    val id: Int,
    val fileName: String,
    val mimeType: String
)

data class SparklyMessage(
    val id: Int = 0,
    val role: String,
    val text: String,
    val attachments: List<SparklyAttachment> = emptyList(),
    val localFileNames: List<String> = emptyList()
)

data class AdminBadgeCounts(
    val pendingSupportRequests: Int = 0,
    val pendingSparklyRequests: Int = 0
)

data class SparklyAdminSettings(
    val enabled: Boolean = true,
    val dailyLimit: Int = 20,
    val modelId: String = ""
)

data class SparklyAdminLearner(
    val id: Int,
    val name: String,
    val username: String,
    val sparklyStatus: String,
    val requestNote: String,
    val dailyLimitOverride: Int?,
    val messagesToday: Int,
    val totalMessages: Int
)

data class SparklyAdminOverview(
    val configured: Boolean = true,
    val settings: SparklyAdminSettings = SparklyAdminSettings(),
    val models: List<AiModelItem> = emptyList(),
    val learners: List<SparklyAdminLearner> = emptyList()
)

// --- Bookly LM Models ---

data class BooklyNotebook(
    val id: Int,
    val title: String,
    val sourceCount: Int = 0,
    val messageCount: Int = 0
)

data class BooklyPart(
    val id: Int,
    val partIndex: Int,
    val partLabel: String,
    val startPage: Int,
    val endPage: Int,
    val fileSize: Long,
    val status: String,
    val errorMessage: String,
    val canSplit: Boolean
)

data class BooklySource(
    val id: Int,
    val displayName: String,
    val fileSize: Long,
    val status: String,
    val errorMessage: String,
    val parts: List<BooklyPart> = emptyList()
)

data class BooklyMessage(
    val id: Int = 0,
    val role: String,
    val text: String,
    val model: String = ""
)
