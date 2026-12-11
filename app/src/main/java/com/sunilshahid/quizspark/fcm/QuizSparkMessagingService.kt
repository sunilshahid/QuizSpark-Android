package com.sunilshahid.quizspark.fcm

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.sunilshahid.quizspark.MainActivity
import com.sunilshahid.quizspark.data.QuizSparkApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class QuizSparkMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        val api = QuizSparkApi(applicationContext)
        CoroutineScope(Dispatchers.IO).launch {
            if (api.getLearnerToken().isNotBlank()) {
                runCatching { api.registerLearnerFcmToken(token) }
            }
            if (api.getAdminToken().isNotBlank()) {
                runCatching { api.registerAdminFcmToken(token) }
            }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val title = message.notification?.title ?: message.data["title"] ?: "QuizSpark"
        val body = message.notification?.body ?: message.data["body"] ?: "You have a new update."
        val channelId = message.data["channel_id"] ?: "quizspark_general"

        showNotification(title, body, channelId)
    }

    private fun showNotification(title: String, body: String, channelId: String) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channels = listOf(
                NotificationChannel("quizspark_tests", "Assigned Tests", NotificationManager.IMPORTANCE_HIGH),
                NotificationChannel("quizspark_admin", "Admin Alerts", NotificationManager.IMPORTANCE_HIGH),
                NotificationChannel("quizspark_general", "General Updates", NotificationManager.IMPORTANCE_DEFAULT),
            )
            channels.forEach { manager.createNotificationChannel(it) }
        }

        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            System.currentTimeMillis().toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()

        manager.notify(System.currentTimeMillis().toInt(), notification)
    }
}
