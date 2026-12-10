package com.sumizuri.app

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper

// The activity that holds a view, which sits under any number of wrappers.
internal fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}
