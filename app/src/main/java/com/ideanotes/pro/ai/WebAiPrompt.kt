package com.ideanotes.pro.ai

// A failed copy leaves the previous clipboard item available for accidental pasting.
internal fun prepareWebAiPrompt(payload: String?, copy: (String) -> Boolean): Boolean =
    payload.isNullOrBlank() || copy(payload)
