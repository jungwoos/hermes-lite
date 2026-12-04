package com.ssunday.hermeslite

import com.ssunday.hermeslite.net.HermesException
import java.io.IOException
import kotlinx.coroutines.TimeoutCancellationException

/** An IOException whose message is already text for the user (ours, not the library's). */
class UserFacingException(message: String) : IOException(message)

/** What to show: string resource [id] filled with [arg], or [raw] text that is already for people. */
data class NoticeText(val id: Int = 0, val arg: Int? = null, val raw: String? = null)

/** Turns a failure into a human message; never exposes a library's English exception text. */
fun noticeFor(e: Throwable): NoticeText = when {
    e is UserFacingException -> NoticeText(raw = e.message.orEmpty())
    e is TimeoutCancellationException || e is IOException -> NoticeText(R.string.err_unreachable)
    e is HermesException && e.code == 0 && e.message in setOf("socket is closed", "not connected") -> NoticeText(R.string.err_unreachable)
    e is HermesException && e.code == 401 -> NoticeText(R.string.err_sign_in)
    e is HermesException -> NoticeText(R.string.err_generic, e.code)
    else -> NoticeText(R.string.err_generic, 0)
}
