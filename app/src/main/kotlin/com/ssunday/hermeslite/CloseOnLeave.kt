package com.ssunday.hermeslite

import com.ssunday.hermeslite.net.HermesException

/** The runtime to close when leaving a chat: only an idle, attached, non-bot session. */
fun closeOnLeave(sessionId: String?, isBot: Boolean, running: Boolean, asking: Boolean): String? =
    sessionId.takeIf { !isBot && !running && !asking }

/** String resource for a failed delete; 4023 means the host still runs the chat. */
fun deleteNoticeFor(e: Throwable): Int =
    if (e is HermesException && e.code == 4023) R.string.err_delete_open else R.string.err_delete
