package com.sunilshahid.quizspark.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class QuizSparkApi(private val context: Context) {

    companion object {
        private const val BASE_URL = "https://quiz.sunils.me/api"
        private const val PREFS = "quizspark_prefs"
        private const val KEY_LEARNER_TOKEN = "learner_token"
        private const val KEY_ADMIN_TOKEN = "admin_token"
        private const val KEY_DARK_MODE = "dark_mode"
    }

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    fun getLearnerToken(): String = prefs.getString(KEY_LEARNER_TOKEN, "") ?: ""
    fun setLearnerToken(token: String) = prefs.edit().putString(KEY_LEARNER_TOKEN, token).apply()

    fun getAdminToken(): String = prefs.getString(KEY_ADMIN_TOKEN, "") ?: ""
    fun setAdminToken(token: String) = prefs.edit().putString(KEY_ADMIN_TOKEN, token).apply()

    fun isDarkMode(): Boolean = prefs.getBoolean(KEY_DARK_MODE, false)
    fun setDarkMode(enabled: Boolean) = prefs.edit().putBoolean(KEY_DARK_MODE, enabled).apply()

    fun syncCurrentFcmTokens() {
        FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
            if (token.isNullOrBlank()) return@addOnSuccessListener
            Thread {
                if (getLearnerToken().isNotBlank()) runCatching { registerLearnerFcmTokenSync(token) }
                if (getAdminToken().isNotBlank()) runCatching { registerAdminFcmTokenSync(token) }
            }.start()
        }
    }

    private suspend fun requestJson(
        path: String,
        method: String = "GET",
        body: JSONObject? = null
    ): JSONObject = withContext(Dispatchers.IO) {
        val builder = Request.Builder().url("$BASE_URL$path")
        val lToken = getLearnerToken()
        if (lToken.isNotBlank()) builder.addHeader("x-learner-token", lToken)
        val aToken = getAdminToken()
        if (aToken.isNotBlank()) builder.addHeader("Authorization", "Bearer $aToken")

        val reqBody = body?.toString()?.toRequestBody(jsonMedia)
        when (method) {
            "POST" -> builder.post(reqBody ?: "{}".toRequestBody(jsonMedia))
            "PATCH" -> builder.patch(reqBody ?: "{}".toRequestBody(jsonMedia))
            "PUT" -> builder.put(reqBody ?: "{}".toRequestBody(jsonMedia))
            "DELETE" -> if (reqBody != null) builder.delete(reqBody) else builder.delete()
            else -> builder.get()
        }

        client.newCall(builder.build()).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            val json = runCatching { JSONObject(raw) }.getOrElse { JSONObject() }
            if (!res.isSuccessful) {
                throw IllegalStateException(json.optString("error", "Request failed (${res.code})"))
            }
            json
        }
    }

    // --- Learners & Auth ---

    suspend fun createLearner(
        name: String,
        username: String,
        password: String,
        age: Int,
        gender: String
    ): Learner {
        val res = requestJson(
            "/learners",
            "POST",
            JSONObject()
                .put("name", name)
                .put("username", username)
                .put("password", password)
                .put("age", age)
                .put("gender", gender)
        )
        val l = parseLearner(res.getJSONObject("learner"))
        setLearnerToken(l.sessionToken)
        syncCurrentFcmTokens()
        return l
    }

    suspend fun loginLearner(username: String, password: String): Learner {
        val res = requestJson(
            "/learners/login",
            "POST",
            JSONObject().put("username", username).put("password", password)
        )
        val l = parseLearner(res.getJSONObject("learner"))
        setLearnerToken(l.sessionToken)
        syncCurrentFcmTokens()
        return l
    }

    suspend fun getCurrentLearner(): Learner {
        val res = requestJson("/learners/me")
        return parseLearner(res.getJSONObject("learner"))
    }

    suspend fun submitSupportRequest(username: String, type: String, message: String): String {
        val res = requestJson(
            "/learners/requests",
            "POST",
            JSONObject()
                .put("username", username)
                .put("request_type", type)
                .put("message", message)
        )
        return res.optString("info", "Request sent to Admin.")
    }

    suspend fun registerLearnerFcmToken(fcmToken: String) = withContext(Dispatchers.IO) {
        registerLearnerFcmTokenSync(fcmToken)
    }

    private fun registerLearnerFcmTokenSync(fcmToken: String) {
        val lToken = getLearnerToken()
        if (lToken.isBlank()) return
        val req = Request.Builder()
            .url("$BASE_URL/learners/fcm-token")
            .addHeader("x-learner-token", lToken)
            .post(JSONObject().put("token", fcmToken).toString().toRequestBody(jsonMedia))
            .build()
        client.newCall(req).execute().close()
    }

    // --- Admin Auth & FCM ---

    suspend fun adminLogin(email: String, password: String): AdminUser {
        val res = requestJson(
            "/auth/login",
            "POST",
            JSONObject().put("email", email).put("password", password)
        )
        setAdminToken(res.getString("token"))
        syncCurrentFcmTokens()
        return parseAdmin(res.getJSONObject("admin"))
    }

    suspend fun getAdminMe(): AdminUser {
        val res = requestJson("/auth/me")
        return parseAdmin(res.getJSONObject("admin"))
    }

    suspend fun adminLogout() {
        runCatching { requestJson("/auth/fcm-token", "DELETE") }
        setAdminToken("")
    }

    suspend fun registerAdminFcmToken(fcmToken: String) = withContext(Dispatchers.IO) {
        registerAdminFcmTokenSync(fcmToken)
    }

    private fun registerAdminFcmTokenSync(fcmToken: String) {
        val aToken = getAdminToken()
        if (aToken.isBlank()) return
        val req = Request.Builder()
            .url("$BASE_URL/auth/fcm-token")
            .addHeader("Authorization", "Bearer $aToken")
            .post(JSONObject().put("token", fcmToken).toString().toRequestBody(jsonMedia))
            .build()
        client.newCall(req).execute().close()
    }

    // --- Student Practice, Tests & Progress ---

    suspend fun getMeta(): MetaData {
        val res = requestJson("/mcqs/meta")
        val combosArr = res.optJSONArray("combinations") ?: JSONArray()
        val combos = List(combosArr.length()) { i ->
            val o = combosArr.getJSONObject(i)
            FilterCombo(
                book = o.optString("book", ""),
                unit = o.optString("unit", ""),
                chapter = o.optString("chapter", ""),
                unitTopic = o.optString("unit_topic", ""),
                count = o.optInt("count", 0)
            )
        }
        return MetaData(
            totalMcqs = res.optInt("total_mcqs", 0),
            books = parseNameList(res.optJSONArray("books")),
            units = parseNameList(res.optJSONArray("units")),
            chapters = parseNameList(res.optJSONArray("chapters")),
            topics = parseNameList(res.optJSONArray("topics")),
            tags = parseNameList(res.optJSONArray("tags")).ifEmpty {
                listOf("Past Paper", "General", "Book Question")
            },
            combinations = combos
        )
    }

    suspend fun countMcqs(
        book: String,
        unit: String,
        chapter: String,
        topic: String,
        tags: List<String>
    ): Int {
        val qs = buildString {
            append("book=${Uri.encode(book)}")
            append("&unit=${Uri.encode(unit)}")
            append("&chapter=${Uri.encode(chapter)}")
            append("&unit_topic=${Uri.encode(topic)}")
            if (tags.isNotEmpty()) append("&tags=${Uri.encode(tags.joinToString(","))}")
        }
        val res = requestJson("/mcqs/count?$qs")
        return res.optInt("count", 0)
    }

    suspend fun getPracticeMcqs(
        book: String,
        unit: String,
        chapter: String,
        topic: String,
        tags: List<String>,
        limit: String
    ): List<McqItem> {
        val qs = buildString {
            append("limit=${Uri.encode(limit)}")
            if (book.isNotBlank() && book != "ALL") append("&book=${Uri.encode(book)}")
            if (unit.isNotBlank() && unit != "ALL") append("&unit=${Uri.encode(unit)}")
            if (chapter.isNotBlank() && chapter != "ALL") append("&chapter=${Uri.encode(chapter)}")
            if (topic.isNotBlank() && topic != "ALL") append("&unit_topic=${Uri.encode(topic)}")
            if (tags.isNotEmpty()) append("&tags=${Uri.encode(tags.joinToString(","))}")
        }
        val res = requestJson("/mcqs/practice?$qs")
        return parseMcqs(res.optJSONArray("mcqs"))
    }

    suspend fun submitPracticeAnswer(mcqId: Int, selectedOption: String): PracticeAnswerResult {
        val res = requestJson(
            "/mcqs/practice/answer",
            "POST",
            JSONObject().put("mcq_id", mcqId).put("selected_option", selectedOption)
        )
        return PracticeAnswerResult(
            isCorrect = res.optBoolean("is_correct", false),
            correctOption = res.optString("correct_option", ""),
            explanation = res.optString("explanation", ""),
            currentStreak = res.optInt("current_streak", 0),
            bestStreak = res.optInt("best_streak", 0)
        )
    }

    suspend fun getPublishedTestsInfo(): PublishedTestsResponse {
        val res = requestJson("/tests/published")
        val arr = res.optJSONArray("tests") ?: JSONArray()
        val tests = List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            val attempt = o.optJSONObject("my_attempt")
            val tagArr = o.optJSONArray("tags")
            val tagList = if (tagArr != null) List(tagArr.length()) { idx -> tagArr.optString(idx) }.filter { it.isNotBlank() } else emptyList()
            PublishedTest(
                id = o.getInt("id"),
                title = o.optString("title"),
                description = o.optString("description"),
                book = o.optString("book", "ALL"),
                unit = o.optString("unit", "ALL"),
                chapter = o.optString("chapter", "ALL"),
                unitTopic = o.optString("unit_topic", "ALL"),
                tags = tagList,
                questionCount = o.optInt("question_count", 0),
                timeLimitMin = o.optInt("time_limit_min", 0),
                isActive = o.optBoolean("is_active", true),
                attempted = attempt != null,
                score = attempt?.optInt("correct_count", 0) ?: 0,
                total = attempt?.optInt("total_questions", 0) ?: 0,
                accuracy = attempt?.optInt("accuracy", 0) ?: 0
            )
        }
        return PublishedTestsResponse(
            tests = tests,
            pendingCount = res.optInt("pending_count", tests.count { !it.attempted })
        )
    }

    suspend fun getPublishedTests(): List<PublishedTest> = getPublishedTestsInfo().tests

    suspend fun startPublishedTest(testId: Int): Triple<Int, Int, List<McqItem>> {
        val res = requestJson("/tests/published/$testId/start", "POST")
        val sessionId = res.getJSONObject("session").getInt("id")
        val pt = res.optJSONObject("published_test") ?: res.optJSONObject("test")
        val timeLimit = pt?.optInt("time_limit_min", 0) ?: 0
        val mcqs = parseMcqs(res.optJSONArray("questions") ?: res.optJSONArray("mcqs"))
        return Triple(sessionId, timeLimit, mcqs)
    }

    suspend fun startSelfTest(
        book: String,
        unit: String,
        chapter: String,
        topic: String,
        tags: List<String>,
        countValue: Any
    ): Pair<Int, List<McqItem>> {
        val body = JSONObject().put("count", countValue)
        if (book.isNotBlank() && book != "ALL") body.put("book", book)
        if (unit.isNotBlank() && unit != "ALL") body.put("unit", unit)
        if (chapter.isNotBlank() && chapter != "ALL") body.put("chapter", chapter)
        if (topic.isNotBlank() && topic != "ALL") body.put("unit_topic", topic)
        if (tags.isNotEmpty()) {
            val tArr = JSONArray()
            tags.forEach { tArr.put(it) }
            body.put("tags", tArr)
        }
        val res = requestJson("/tests/start", "POST", body)
        val sessionId = res.getJSONObject("session").getInt("id")
        val mcqs = parseMcqs(res.optJSONArray("questions") ?: res.optJSONArray("mcqs"))
        return sessionId to mcqs
    }

    suspend fun submitTest(
        sessionId: Int,
        answers: Map<Int, String>,
        elapsedSec: Int,
        title: String = ""
    ): SessionResult {
        val arr = JSONArray()
        answers.forEach { (mcqId, opt) ->
            arr.put(JSONObject().put("mcq_id", mcqId).put("selected_option", opt))
        }
        val res = requestJson("/tests/$sessionId/submit", "POST", JSONObject().put("answers", arr))

        val chapArr = res.optJSONArray("chapter_breakdown") ?: JSONArray()
        val chapters = List(chapArr.length()) { i ->
            val c = chapArr.getJSONObject(i)
            ChapterBreakdownItem(
                chapter = c.optString("chapter", "General"),
                total = c.optInt("total", 0),
                right = c.optInt("right", 0),
                accuracy = c.optInt("accuracy", 0)
            )
        }

        val revArr = res.optJSONArray("review") ?: JSONArray()
        val review = List(revArr.length()) { i ->
            val r = revArr.getJSONObject(i)
            val tagArr = r.optJSONArray("tags")
            val tags = if (tagArr != null) List(tagArr.length()) { idx -> tagArr.optString(idx) }.filter { it.isNotBlank() } else emptyList()
            val mcq = McqItem(
                id = r.optInt("id", i),
                book = r.optString("book", ""),
                unit = r.optString("unit", ""),
                chapter = r.optString("chapter", ""),
                unitTopic = r.optString("unit_topic", ""),
                questionText = r.optString("question_text", ""),
                optionA = r.optString("option_a", ""),
                optionB = r.optString("option_b", ""),
                optionC = r.optString("option_c", ""),
                optionD = r.optString("option_d", ""),
                correctOption = r.optString("correct_option", ""),
                explanation = r.optString("explanation", ""),
                tags = tags
            )
            SessionReviewItem(
                mcq = mcq,
                selectedOption = r.optString("selected_option", ""),
                isCorrect = r.optBoolean("is_correct", false),
                correctOption = r.optString("correct_option", ""),
                explanation = r.optString("explanation", "")
            )
        }

        val totalQ = res.optInt("total_questions", answers.size)
        val correctC = res.optInt("correct_count", 0)
        val wrongC = res.optInt("wrong_count", (totalQ - correctC).coerceAtLeast(0))
        val acc = res.optInt("accuracy", if (totalQ > 0) (correctC * 100) / totalQ else 0)

        return SessionResult(
            mode = "test",
            title = title,
            totalQuestions = totalQ,
            correctCount = correctC,
            wrongCount = wrongC,
            accuracy = acc,
            bestStreakInSession = res.optInt("max_streak_in_test", 0),
            timeTakenSec = elapsedSec,
            chapterBreakdown = chapters,
            review = review
        )
    }

    suspend fun getLearnerProgress(): ProgressData {
        val res = requestJson("/learners/progress")
        val ov = res.optJSONObject("summary") ?: res.optJSONObject("overview") ?: JSONObject()

        val chArr = res.optJSONArray("chapters") ?: JSONArray()
        val chapters = List(chArr.length()) { i ->
            val c = chArr.getJSONObject(i)
            val attempted = c.optInt("attempted", c.optInt("total", 0))
            val right = c.optInt("right_count", c.optInt("correct", 0))
            ChapterStat(
                chapter = c.optString("chapter", "General"),
                total = attempted,
                correct = right,
                accuracy = c.optInt("accuracy", if (attempted > 0) (right * 100) / attempted else 0)
            )
        }

        val weakArr = res.optJSONArray("needs_improvement") ?: JSONArray()
        val weakTopics = List(weakArr.length()) { i ->
            val w = weakArr.getJSONObject(i)
            WeakTopicStat(
                chapter = w.optString("chapter", "General"),
                topic = w.optString("unit_topic", ""),
                attempted = w.optInt("attempted", 0),
                wrongCount = w.optInt("wrong_count", 0),
                accuracy = w.optInt("accuracy", 0)
            )
        }

        val rtArr = res.optJSONArray("recent_tests") ?: JSONArray()
        val recentTests = List(rtArr.length()) { i ->
            val t = rtArr.getJSONObject(i)
            val title = t.optString("published_test_title", "")
                .ifBlank { t.optString("chapter_filter", "") }
                .ifBlank { "All Chapters (Full Book)" }
            RecentTestItem(
                id = t.optInt("id", i),
                title = title,
                tagFilter = t.optString("tag_filter", ""),
                correctCount = t.optInt("correct_count", 0),
                totalQuestions = t.optInt("total_questions", 0),
                accuracy = t.optInt("accuracy", 0),
                completedAt = t.optString("completed_at", "").take(10)
            )
        }

        val attArr = res.optJSONArray("attempts") ?: JSONArray()
        val attempts = List(attArr.length()) { i ->
            val a = attArr.getJSONObject(i)
            AttemptHistoryItem(
                attemptId = a.optInt("attempt_id", i),
                chapter = a.optString("chapter", "General"),
                unitTopic = a.optString("unit_topic", ""),
                questionText = a.optString("question_text", ""),
                selectedOption = a.optString("selected_option", ""),
                correctOption = a.optString("correct_option", ""),
                isCorrect = a.optBoolean("is_correct", false),
                explanation = a.optString("explanation", "")
            )
        }

        val totalAttempted = ov.optInt("total_attempted", ov.optInt("total_answered", 0))
        val totalRight = ov.optInt("total_right", ov.optInt("total_correct", 0))
        val totalWrong = ov.optInt("total_wrong", ov.optInt("wrong_count", (totalAttempted - totalRight).coerceAtLeast(0)))
        return ProgressData(
            totalAnswered = totalAttempted,
            totalCorrect = totalRight,
            wrongCount = totalWrong,
            accuracy = ov.optInt("accuracy", if (totalAttempted > 0) (totalRight * 100) / totalAttempted else 0),
            currentStreak = ov.optInt("current_streak", 0),
            bestStreak = ov.optInt("best_streak", 0),
            testsCompleted = ov.optInt("tests_completed", recentTests.size),
            chapters = chapters,
            weakTopics = weakTopics,
            recentTests = recentTests,
            attempts = attempts
        )
    }

    // --- Admin AI, Requests & Tests ---

    suspend fun getAiStatus(): Pair<Boolean, List<AiModelItem>> {
        val res = requestJson("/ai/status")
        val configured = res.optBoolean("configured", false)
        val arr = res.optJSONArray("models") ?: JSONArray()
        val models = List(arr.length()) { i ->
            val m = arr.getJSONObject(i)
            AiModelItem(
                id = m.optInt("id", i),
                modelId = m.getString("model_id"),
                displayName = m.optString("display_name", m.getString("model_id")),
                isDefault = m.optBoolean("is_default", false)
            )
        }
        return configured to models
    }

    suspend fun addAiModel(modelId: String, displayName: String): AiModelItem {
        val res = requestJson(
            "/ai/models",
            "POST",
            JSONObject().put("model_id", modelId).put("display_name", displayName)
        )
        val m = res.getJSONObject("model")
        return AiModelItem(
            id = m.optInt("id", 0),
            modelId = m.getString("model_id"),
            displayName = m.optString("display_name", m.getString("model_id")),
            isDefault = m.optBoolean("is_default", false)
        )
    }

    suspend fun deleteAiModel(id: Int) {
        requestJson("/ai/models/$id", "DELETE")
    }

    suspend fun sendAiChat(
        model: String,
        mode: String,
        message: String,
        history: List<AiChatMessage>,
        fileUris: List<Uri>
    ): Pair<String, List<McqItem>> = withContext(Dispatchers.IO) {
        val multipart = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("model", model)
            .addFormDataPart("mode", mode)
            .addFormDataPart("message", message)

        val histArr = JSONArray()
        history.takeLast(12).forEach {
            histArr.put(JSONObject().put("role", it.role).put("text", it.text))
        }
        multipart.addFormDataPart("history", histArr.toString())

        fileUris.take(5).forEach { uri ->
            val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
            val name = queryFileName(uri) ?: "attachment"
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: ByteArray(0)
            if (bytes.isNotEmpty()) {
                multipart.addFormDataPart(
                    "files",
                    name,
                    bytes.toRequestBody(mime.toMediaType())
                )
            }
        }

        val req = Request.Builder()
            .url("$BASE_URL/ai/chat")
            .addHeader("Authorization", "Bearer ${getAdminToken()}")
            .post(multipart.build())
            .build()

        client.newCall(req).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            val json = runCatching { JSONObject(raw) }.getOrElse { JSONObject() }
            if (!res.isSuccessful) {
                throw IllegalStateException(json.optString("error", "AI request failed (${res.code})"))
            }
            val reply = json.optString("reply", "")
            val mcqs = parseMcqs(json.optJSONArray("mcqs"))
            reply to mcqs
        }
    }

    suspend fun bulkSaveMcqs(
        items: List<McqItem>,
        book: String,
        unit: String,
        chapter: String,
        topic: String,
        status: String
    ): Int {
        val arr = JSONArray()
        items.forEach { m ->
            arr.put(
                JSONObject()
                    .put("book", book)
                    .put("unit", unit)
                    .put("chapter", chapter.ifBlank { m.chapter })
                    .put("unit_topic", topic.ifBlank { m.unitTopic })
                    .put("question_text", m.questionText)
                    .put("option_a", m.optionA)
                    .put("option_b", m.optionB)
                    .put("option_c", m.optionC)
                    .put("option_d", m.optionD)
                    .put("correct_option", m.correctOption)
                    .put("explanation", m.explanation)
                    .put("tags", JSONArray(m.tags.ifEmpty { listOf("General") }))
            )
        }
        val res = requestJson(
            "/mcqs/bulk-save",
            "POST",
            JSONObject().put("items", arr).put("status", status)
        )
        return res.optInt("insertedCount", items.size)
    }

    suspend fun getAdminRequests(): List<SupportRequestItem> {
        val res = requestJson("/admin/requests")
        val arr = res.optJSONArray("requests") ?: JSONArray()
        return List(arr.length()) { i ->
            val r = arr.getJSONObject(i)
            SupportRequestItem(
                id = r.getInt("id"),
                username = r.optString("username"),
                learnerName = r.optString("learner_name"),
                requestType = r.optString("request_type", "password_reset"),
                message = r.optString("message"),
                status = r.optString("status", "pending"),
                adminNote = r.optString("admin_note"),
                createdAt = r.optString("created_at")
            )
        }
    }

    suspend fun resetPasswordFromRequest(reqId: Int, newPassword: String) {
        requestJson(
            "/admin/requests/$reqId/reset-password",
            "POST",
            JSONObject().put("new_password", newPassword)
        )
    }

    suspend fun resolveAdminRequest(reqId: Int, note: String = "") {
        requestJson(
            "/admin/requests/$reqId",
            "PATCH",
            JSONObject().put("admin_note", note)
        )
    }

    suspend fun getAdminPublishedTests(): List<PublishedTest> {
        val res = requestJson("/tests/admin/published")
        val arr = res.optJSONArray("tests") ?: JSONArray()
        return List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            PublishedTest(
                id = o.getInt("id"),
                title = o.optString("title"),
                description = o.optString("description"),
                book = o.optString("book", "ALL"),
                unit = o.optString("unit", "ALL"),
                chapter = o.optString("chapter", "ALL"),
                unitTopic = o.optString("unit_topic", "ALL"),
                questionCount = o.optInt("question_count", 0),
                timeLimitMin = o.optInt("time_limit_min", 0),
                isActive = o.optBoolean("is_active", true),
            )
        }
    }

    suspend fun togglePublishedTest(id: Int, isActive: Boolean) {
        requestJson("/tests/admin/published/$id", "PATCH", JSONObject().put("is_active", isActive))
    }

    suspend fun deletePublishedTest(id: Int) {
        requestJson("/tests/admin/published/$id", "DELETE")
    }

    // --- Sparkly Student AI ---

    private fun parseSparklyStatus(res: JSONObject): SparklyStatus {
        val sugArr = res.optJSONArray("suggestions") ?: JSONArray()
        val suggestions = List(sugArr.length()) { i -> sugArr.optString(i) }.filter { it.isNotBlank() }
        return SparklyStatus(
            configured = res.optBoolean("configured", true),
            globalEnabled = res.optBoolean("global_enabled", res.optBoolean("enabled", true)),
            status = res.optString("status", "none"),
            requestNote = res.optString("request_note", ""),
            dailyLimit = res.optInt("daily_limit", 20),
            usedToday = res.optInt("used_today", 0),
            remainingToday = res.optInt("remaining_today", 20),
            modelId = res.optString("model_id", ""),
            suggestions = suggestions
        )
    }

    suspend fun getSparklyStatus(): SparklyStatus {
        val res = requestJson("/sparkly/status")
        return parseSparklyStatus(res)
    }

    suspend fun requestSparklyAccess(note: String): SparklyStatus {
        val res = requestJson("/sparkly/request", "POST", JSONObject().put("note", note))
        return parseSparklyStatus(res)
    }

    suspend fun getSparklyChats(): List<SparklyChatSummary> {
        val res = requestJson("/sparkly/chats")
        val arr = res.optJSONArray("chats") ?: JSONArray()
        return List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            SparklyChatSummary(
                id = o.optInt("id", 0),
                title = o.optString("title", "Sparkly Chat"),
                updatedAt = o.optString("updated_at", "")
            )
        }
    }

    suspend fun getSparklyChat(chatId: Int): Pair<SparklyChatSummary, List<SparklyMessage>> {
        val res = requestJson("/sparkly/chats/$chatId")
        val c = res.optJSONObject("chat") ?: JSONObject()
        val summary = SparklyChatSummary(
            id = c.optInt("id", chatId),
            title = c.optString("title", "Sparkly Chat"),
            updatedAt = c.optString("updated_at", "")
        )
        val arr = res.optJSONArray("messages") ?: JSONArray()
        val msgs = List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            val attArr = o.optJSONArray("attachments") ?: JSONArray()
            val atts = List(attArr.length()) { j ->
                val a = attArr.getJSONObject(j)
                SparklyAttachment(
                    id = a.optInt("id", 0),
                    fileName = a.optString("file_name", "Image"),
                    mimeType = a.optString("mime_type", "image/jpeg")
                )
            }
            SparklyMessage(
                id = o.optInt("id", 0),
                role = o.optString("role", "assistant"),
                text = o.optString("content", o.optString("text", "")),
                attachments = atts
            )
        }
        return summary to msgs
    }

    suspend fun deleteSparklyChat(chatId: Int) {
        requestJson("/sparkly/chats/$chatId", "DELETE")
    }

    suspend fun sendSparklyStream(
        chatId: Int?,
        prompt: String,
        imageUris: List<Uri>,
        onChunk: (String) -> Unit
    ): Pair<Int, String> = withContext(Dispatchers.IO) {
        val multipart = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("prompt", prompt)
        if (chatId != null && chatId > 0) {
            multipart.addFormDataPart("chat_id", chatId.toString())
        }
        imageUris.take(5).forEachIndexed { idx, uri ->
            val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
            val name = queryFileName(uri) ?: "image_${idx + 1}.jpg"
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            if (bytes != null) {
                multipart.addFormDataPart("files", name, bytes.toRequestBody(mime.toMediaType()))
            }
        }
        val req = Request.Builder()
            .url("$BASE_URL/sparkly/chat/stream")
            .addHeader("x-learner-token", getLearnerToken())
            .post(multipart.build())
            .build()

        var outChatId = chatId ?: 0
        val full = StringBuilder()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) {
                val raw = res.body?.string().orEmpty()
                val msg = runCatching { JSONObject(raw).optString("error") }.getOrNull()
                throw IllegalStateException(msg?.ifBlank { null } ?: "Sparkly request failed (${res.code})")
            }
            val reader = res.body?.charStream()?.buffered() ?: return@use
            var line: String?
            while (reader.readLine().also { line = it } != null) {
                val l = line!!.trim()
                if (!l.startsWith("data:")) continue
                val payloadStr = l.removePrefix("data:").trim()
                if (payloadStr.isEmpty() || payloadStr == "[DONE]") continue
                val ev = runCatching { JSONObject(payloadStr) }.getOrNull() ?: continue
                when (ev.optString("type")) {
                    "meta" -> {
                        val cid = ev.optInt("chat_id", 0)
                        if (cid > 0) outChatId = cid
                    }
                    "delta" -> {
                        val piece = ev.optString("text", "")
                        if (piece.isNotEmpty()) {
                            full.append(piece)
                            withContext(Dispatchers.Main) { onChunk(piece) }
                        }
                    }
                    "done" -> {
                        val cid = ev.optInt("chat_id", 0)
                        if (cid > 0) outChatId = cid
                    }
                    "error" -> {
                        throw IllegalStateException(ev.optString("error", "Sparkly error"))
                    }
                }
            }
        }
        outChatId to full.toString()
    }

    // --- Admin Badge Counts & Sparkly Portal ---

    suspend fun getAdminBadgeCounts(): AdminBadgeCounts {
        val res = requestJson("/sparkly/admin/badge-counts")
        return AdminBadgeCounts(
            pendingSupportRequests = res.optInt("pending_support_requests", 0),
            pendingSparklyRequests = res.optInt("pending_sparkly_requests", 0)
        )
    }

    suspend fun getSparklyAdminOverview(): SparklyAdminOverview {
        val res = requestJson("/sparkly/admin/overview")
        val sObj = res.optJSONObject("settings") ?: JSONObject()
        val settings = SparklyAdminSettings(
            enabled = sObj.optBoolean("enabled", true),
            dailyLimit = sObj.optInt("daily_limit", 20),
            modelId = sObj.optString("model_id", "")
        )
        val mArr = res.optJSONArray("models") ?: JSONArray()
        val models = List(mArr.length()) { i ->
            val o = mArr.getJSONObject(i)
            AiModelItem(
                id = o.optInt("id", i + 1),
                modelId = o.optString("model_id", ""),
                displayName = o.optString("display_name", o.optString("model_id", "")),
                isDefault = o.optBoolean("is_default", false)
            )
        }
        val lArr = res.optJSONArray("learners") ?: JSONArray()
        val learners = List(lArr.length()) { i ->
            val o = lArr.getJSONObject(i)
            SparklyAdminLearner(
                id = o.optInt("id", 0),
                name = o.optString("name", "Student"),
                username = o.optString("username", ""),
                sparklyStatus = o.optString("sparkly_status", "none"),
                requestNote = o.optString("sparkly_request_note", ""),
                dailyLimitOverride = if (o.isNull("sparkly_daily_limit")) null else o.optInt("sparkly_daily_limit"),
                messagesToday = o.optInt("messages_today", 0),
                totalMessages = o.optInt("total_messages", 0)
            )
        }
        return SparklyAdminOverview(
            configured = res.optBoolean("configured", true),
            settings = settings,
            models = models,
            learners = learners
        )
    }

    suspend fun updateSparklyAdminSettings(enabled: Boolean, dailyLimit: Int, modelId: String): SparklyAdminSettings {
        val res = requestJson(
            "/sparkly/admin/settings",
            "PATCH",
            JSONObject()
                .put("enabled", enabled)
                .put("daily_limit", dailyLimit)
                .put("model_id", modelId)
        )
        val sObj = res.optJSONObject("settings") ?: JSONObject()
        return SparklyAdminSettings(
            enabled = sObj.optBoolean("enabled", enabled),
            dailyLimit = sObj.optInt("daily_limit", dailyLimit),
            modelId = sObj.optString("model_id", modelId)
        )
    }

    suspend fun updateSparklyLearnerAccess(learnerId: Int, status: String, dailyLimitOverride: Int? = null) {
        val body = JSONObject().put("status", status)
        if (dailyLimitOverride != null) body.put("daily_limit", dailyLimitOverride)
        requestJson("/sparkly/admin/learners/$learnerId", "PATCH", body)
    }

    // --- Bookly LM (Admin) ---

    suspend fun getBooklyStatus(): Pair<Boolean, List<AiModelItem>> {
        val res = requestJson("/bookly/status")
        val arr = res.optJSONArray("models") ?: JSONArray()
        val models = List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            AiModelItem(
                id = o.optInt("id", i + 1),
                modelId = o.optString("model_id", ""),
                displayName = o.optString("display_name", o.optString("model_id", "")),
                isDefault = o.optBoolean("is_default", false)
            )
        }
        return res.optBoolean("configured", true) to models
    }

    suspend fun getBooklyNotebooks(): List<BooklyNotebook> {
        val res = requestJson("/bookly/notebooks")
        val arr = res.optJSONArray("notebooks") ?: JSONArray()
        return List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            BooklyNotebook(
                id = o.optInt("id", 0),
                title = o.optString("title", "Untitled Notebook"),
                sourceCount = o.optInt("source_count", 0),
                messageCount = o.optInt("message_count", 0)
            )
        }
    }

    suspend fun createBooklyNotebook(title: String): BooklyNotebook {
        val res = requestJson("/bookly/notebooks", "POST", JSONObject().put("title", title))
        val o = res.optJSONObject("notebook") ?: JSONObject()
        return BooklyNotebook(
            id = o.optInt("id", 0),
            title = o.optString("title", title),
            sourceCount = 0,
            messageCount = 0
        )
    }

    suspend fun deleteBooklyNotebook(id: Int) {
        requestJson("/bookly/notebooks/$id", "DELETE")
    }

    suspend fun getBooklyNotebookDetail(id: Int): Pair<List<BooklySource>, List<BooklyMessage>> {
        val res = requestJson("/bookly/notebooks/$id")
        val sArr = res.optJSONArray("sources") ?: JSONArray()
        val sources = List(sArr.length()) { i ->
            val o = sArr.getJSONObject(i)
            val pArr = o.optJSONArray("parts") ?: JSONArray()
            val parts = List(pArr.length()) { j ->
                val p = pArr.getJSONObject(j)
                BooklyPart(
                    id = p.optInt("id", 0),
                    partIndex = p.optInt("part_index", j + 1),
                    partLabel = p.optString("part_label", "Part ${j + 1}"),
                    startPage = p.optInt("start_page", 0),
                    endPage = p.optInt("end_page", 0),
                    fileSize = p.optLong("file_size", 0L),
                    status = p.optString("status", "ready"),
                    errorMessage = p.optString("error_message", ""),
                    canSplit = p.optBoolean("can_split", false)
                )
            }
            BooklySource(
                id = o.optInt("id", 0),
                displayName = o.optString("display_name", "Source"),
                fileSize = o.optLong("file_size", 0L),
                status = o.optString("status", "ready"),
                errorMessage = o.optString("error_message", ""),
                parts = parts
            )
        }
        val mArr = res.optJSONArray("messages") ?: JSONArray()
        val messages = List(mArr.length()) { i ->
            val o = mArr.getJSONObject(i)
            BooklyMessage(
                id = o.optInt("id", 0),
                role = o.optString("role", "assistant"),
                text = o.optString("content", o.optString("text", "")),
                model = o.optString("model_id", "")
            )
        }
        return sources to messages
    }

    suspend fun uploadBooklySource(notebookId: Int, uri: Uri) = withContext(Dispatchers.IO) {
        val mime = context.contentResolver.getType(uri) ?: "application/pdf"
        val name = queryFileName(uri) ?: "document.pdf"
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Could not read selected file")
        val multipart = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("file", name, bytes.toRequestBody(mime.toMediaType()))
            .build()
        val req = Request.Builder()
            .url("$BASE_URL/bookly/notebooks/$notebookId/sources")
            .addHeader("Authorization", "Bearer ${getAdminToken()}")
            .post(multipart)
            .build()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) {
                val raw = res.body?.string().orEmpty()
                val msg = runCatching { JSONObject(raw).optString("error") }.getOrNull()
                throw IllegalStateException(msg?.ifBlank { null } ?: "Source upload failed (${res.code})")
            }
        }
    }

    suspend fun deleteBooklySource(notebookId: Int, sourceId: Int) {
        requestJson("/bookly/notebooks/$notebookId/sources/$sourceId", "DELETE")
    }

    suspend fun splitBooklyPart(notebookId: Int, sourceId: Int, partId: Int) {
        requestJson("/bookly/notebooks/$notebookId/sources/$sourceId/parts/$partId/split", "POST")
    }

    suspend fun sendBooklyChatStream(
        notebookId: Int,
        prompt: String,
        model: String,
        selectedSourceIds: List<Int>,
        selectedPartIds: List<Int>,
        onChunk: (String) -> Unit
    ): String = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("prompt", prompt)
            .put("model_id", model)
            .put("source_ids", JSONArray(selectedSourceIds))
            .put("part_ids", JSONArray(selectedPartIds))
        val req = Request.Builder()
            .url("$BASE_URL/bookly/notebooks/$notebookId/chat/stream")
            .addHeader("Authorization", "Bearer ${getAdminToken()}")
            .post(body.toString().toRequestBody(jsonMedia))
            .build()

        val full = StringBuilder()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) {
                val raw = res.body?.string().orEmpty()
                val msg = runCatching { JSONObject(raw).optString("error") }.getOrNull()
                throw IllegalStateException(msg?.ifBlank { null } ?: "Bookly chat failed (${res.code})")
            }
            val reader = res.body?.charStream()?.buffered() ?: return@use
            var line: String?
            while (reader.readLine().also { line = it } != null) {
                val l = line!!.trim()
                if (!l.startsWith("data:")) continue
                val payloadStr = l.removePrefix("data:").trim()
                if (payloadStr.isEmpty() || payloadStr == "[DONE]") continue
                val ev = runCatching { JSONObject(payloadStr) }.getOrNull() ?: continue
                when (ev.optString("type")) {
                    "delta" -> {
                        val piece = ev.optString("text", "")
                        if (piece.isNotEmpty()) {
                            full.append(piece)
                            withContext(Dispatchers.Main) { onChunk(piece) }
                        }
                    }
                    "error" -> throw IllegalStateException(ev.optString("error", "Bookly chat error"))
                }
            }
        }
        full.toString()
    }

    private fun queryFileName(uri: Uri): String? {
        return context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
        }
    }

    private fun parseNameList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return List(arr.length()) { i ->
            val item = arr.get(i)
            if (item is JSONObject) item.optString("name") else item.toString()
        }.filter { it.isNotBlank() }
    }

    private fun parseLearner(o: JSONObject): Learner = Learner(
        id = o.optInt("id", 0),
        name = o.optString("name", "Student"),
        username = o.optString("username", ""),
        age = o.optInt("age", 18),
        gender = o.optString("gender", ""),
        sessionToken = o.optString("session_token", ""),
        currentStreak = o.optInt("current_streak", 0),
        bestStreak = o.optInt("best_streak", 0)
    )

    private fun parseAdmin(o: JSONObject): AdminUser = AdminUser(
        id = o.optInt("id", 0),
        name = o.optString("name", "Admin"),
        email = o.optString("email", ""),
        isSuperAdmin = o.optBoolean("is_super_admin", false),
        canUpload = o.optBoolean("can_upload", false),
        canManageBank = o.optBoolean("can_manage_bank", false),
        canCreateTests = o.optBoolean("can_create_tests", false),
        canViewTestResults = o.optBoolean("can_view_test_results", false),
        canViewData = o.optBoolean("can_view_data", false),
        canCreateAdmin = o.optBoolean("can_create_admin", false),
        canUseAi = o.optBoolean("can_use_ai", false),
        canUseBooklyLm = o.optBoolean("can_use_bookly_lm", false)
    )

    private fun parseMcqs(arr: JSONArray?): List<McqItem> {
        if (arr == null) return emptyList()
        return List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            val tagsArr = o.optJSONArray("tags") ?: JSONArray()
            McqItem(
                id = o.optInt("id", 0),
                book = o.optString("book", ""),
                unit = o.optString("unit", ""),
                chapter = o.optString("chapter", ""),
                unitTopic = o.optString("unit_topic", ""),
                questionText = o.optString("question_text", ""),
                optionA = o.optString("option_a", ""),
                optionB = o.optString("option_b", ""),
                optionC = o.optString("option_c", ""),
                optionD = o.optString("option_d", ""),
                correctOption = o.optString("correct_option", ""),
                explanation = o.optString("explanation", ""),
                tags = List(tagsArr.length()) { j -> tagsArr.optString(j) }
            )
        }
    }
}
