package com.ssunday.hermeslite

/** A chat that must attach to an existing host session may not send until it has; a dropped link never sends. */
fun canSend(lost: Boolean, needsAttach: Boolean, attached: Boolean): Boolean = !lost && (!needsAttach || attached)
