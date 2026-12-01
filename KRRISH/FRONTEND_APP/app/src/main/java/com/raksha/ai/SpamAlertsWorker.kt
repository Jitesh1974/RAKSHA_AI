#!/usr/bin/env kotlin


package com.raksha.ai

import android.content.Context
import android.util.Log

import androidx.work.Worker
import androidx.work.WorkerParameters

import okhttp3.OkHttpClient
import okhttp3.Request

import org.json.JSONObject

import java.io.IOException
import java.util.concurrent.TimeUnit

class SpamAlertsWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : Worker(appContext, workerParams) {

    companion object {
        private const val TAG = "SpamAlertsWorker"
        private const val PREFS = "raksha_spam_monitor"
        private const val SEEN_IDS = "seen_alert_ids"
        private const val BASELINE_DONE = "baseline_done"

        private val client = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    override fun doWork(): Result {
        val baseUrl = BuildConfig.SPAM_NOTIFY_BASE_URL
            .trimEnd('/')

        val apiKey = BuildConfig.SPAM_NOTIFY_API_KEY

        if (baseUrl.isBlank() || apiKey.isBlank()) {
            Log.e(TAG, "Backend URL or API key is missing")
            return Result.failure()
        }

        val request = Request.Builder()
            .url("$baseUrl/api/alerts?limit=200")
            .header("X-API-Key", apiKey)
            .get()
            .build()

        val prefs = applicationContext.getSharedPreferences(
            PREFS,
            Context.MODE_PRIVATE
        )

        return try {
            client.newCall(request).execute().use { response ->

                if (!response.isSuccessful) {
                    Log.e(
                        TAG,
                        "Alerts request failed: HTTP ${response.code}"
                    )

                    return when {
                        response.code == 401 ||
                                response.code == 403 -> Result.failure()

                        response.code in 500..599 -> Result.retry()

                        else -> Result.failure()
                    }
                }

                val responseBody = response.body?.string()
                    ?: return Result.retry()

                val json = JSONObject(responseBody)
                val alerts = json.optJSONArray("alerts")
                    ?: return Result.retry()

                val currentIds = mutableSetOf<String>()
                val seen = prefs.getStringSet(
                    SEEN_IDS,
                    emptySet()
                )?.toMutableSet() ?: mutableSetOf()

                // First run: record existing alerts without showing
                // historical notifications to the user.
                if (!prefs.getBoolean(BASELINE_DONE, false)) {

                    for (i in 0 until alerts.length()) {
                        val alert = alerts.optJSONObject(i)
                            ?: continue

                        val id = alert.optString(
                            "message_id",
                            alert.optString("alert_id", "")
                        )

                        if (id.isNotBlank()) {
                            currentIds.add(id)
                        }
                    }

                    seen.addAll(currentIds)

                    prefs.edit()
                        .putStringSet(SEEN_IDS, HashSet(seen))
                        .putBoolean(BASELINE_DONE, true)
                        .apply()

                    Log.i(
                        TAG,
                        "Initial baseline saved: ${currentIds.size} alerts"
                    )

                    return Result.success()
                }

                var notificationCount = 0

                for (i in 0 until alerts.length()) {
                    val alert = alerts.optJSONObject(i)
                        ?: continue

                    val id = alert.optString(
                        "message_id",
                        alert.optString("alert_id", "")
                    )

                    if (id.isBlank() || id in seen) {
                        continue
                    }

                    // Only notify for the backend's explicit
                    // recovery-candidate decision.
                    if (!alert.optBoolean(
                            "candidate_legitimate",
                            false
                        )
                    ) {
                        continue
                    }

                    val shown = SpamNotificationHelper.show(
                        context = applicationContext,
                        messageId = id,
                        sender = alert.optString("sender", ""),
                        subject = alert.optString("subject", "")
                    )

                    if (shown) {
                        seen.add(id)

                        // Persist immediately after successful display.
                        prefs.edit()
                            .putStringSet(SEEN_IDS, HashSet(seen))
                            .apply()

                        notificationCount++

                        Log.i(
                            TAG,
                            "Recovery notification displayed for $id"
                        )
                    } else {
                        Log.w(
                            TAG,
                            "Notification unavailable; will retry $id"
                        )
                    }
                }

                Log.i(
                    TAG,
                    "Polling complete; new notifications: $notificationCount"
                )

                Result.success()
            }

        } catch (exc: IOException) {
            Log.e(TAG, "Cannot reach Spam Notify backend", exc)
            Result.retry()
        } catch (exc: Exception) {
            Log.e(TAG, "Unexpected alert polling error", exc)
            Result.retry()
        }
    }
}
