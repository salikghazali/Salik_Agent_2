package com.salik.agent.core.util

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.widget.Toast
import androidx.fragment.app.FragmentActivity
import com.salik.agent.AppGraph
import com.salik.agent.SalikApp

/**
 * Safely unwraps [ContextWrapper] chains to find a [FragmentActivity] without crashing.
 */
tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}

/**
 * Safely resolves [AppGraph] without unsafe `as SalikApp` casts.
 */
fun Context.salikAppGraphOrNull(): AppGraph? {
    return (applicationContext as? SalikApp)?.appGraph
}

/**
 * Starts an Activity safely, catching ActivityNotFoundException / SecurityException /
 * IllegalStateException and showing a friendly Toast instead of crashing.
 */
fun Context.safeStartActivity(
    intent: Intent,
    fallbackMessage: String = "No compatible app found for this action"
): Boolean {
    return runCatching {
        val target = Intent(intent)
        if (this !is Activity) {
            target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(target)
        true
    }.getOrElse {
        runCatching {
            Toast.makeText(this, fallbackMessage, Toast.LENGTH_SHORT).show()
        }
        false
    }
}
