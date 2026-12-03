package com.ssunday.hermeslite

import com.ssunday.hermeslite.net.HermesException

/** Retries while the app is visible; backoff seconds per attempt, the last step repeats. */
const val MAX_RETRIES = 8
private val BACKOFF_SECONDS = longArrayOf(1, 2, 5, 10, 30)

/** Only a refused sign-in (401) or a host that isn't Hermes (-1) ends the session; everything else is transient. */
fun isFatal(e: Exception): Boolean = e is HermesException && (e.code == 401 || e.code == -1)

/** Delay in milliseconds before retry number [attempt] (0-based). */
fun retryDelay(attempt: Int): Long = BACKOFF_SECONDS[attempt.coerceIn(0, BACKOFF_SECONDS.lastIndex)] * 1000
