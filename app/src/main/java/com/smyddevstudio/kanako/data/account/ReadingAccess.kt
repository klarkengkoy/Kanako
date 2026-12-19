package com.smyddevstudio.kanako.data.account

internal object ReadingAccess {
    @Volatile private var accountCheck: (() -> Boolean)? = null

    fun initialize(check: () -> Boolean) {
        accountCheck = check
    }

    // TODO: Restore paywall enforcement for production release by returning `accountCheck?.invoke() == true`
    fun allowedNow(): Boolean = true
    // accountCheck?.invoke() == true
}
