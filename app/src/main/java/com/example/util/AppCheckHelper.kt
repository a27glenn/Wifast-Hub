package com.example.util

import android.content.Context
import android.content.Intent
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

/**
 * Configures Firebase App Check right after super.onCreate() and before Compose setContent.
 * Handles debug token injection synchronously via commit() so the first App Check exchange picks it up.
 */
fun configureAppCheck(context: Context, intent: Intent?) {
    val app = if (FirebaseApp.getApps(context).isEmpty()) {
        FirebaseApp.initializeApp(context)
    } else {
        FirebaseApp.getInstance()
    } ?: return

    val appCheck = FirebaseAppCheck.getInstance()
    if (BuildConfig.DEBUG) {
        val debugToken = intent?.getStringExtra("FIREBASE_APPCHECK_DEBUG_TOKEN")
        if (!debugToken.isNullOrBlank()) {
            val persistenceKey = app.persistenceKey
            context.getSharedPreferences(
                "com.google.firebase.appcheck.debug.store.$persistenceKey",
                Context.MODE_PRIVATE
            ).edit()
                .putString("com.google.firebase.appcheck.debug.DEBUG_SECRET", debugToken.trim())
                .commit()
        }
        appCheck.installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance())
    } else {
        val siteKeyResId = context.resources.getIdentifier(
            "recaptcha_site_key",
            "string",
            context.packageName
        )
        val siteKey = if (siteKeyResId != 0) context.getString(siteKeyResId).trim() else ""
        if (siteKey.isNotEmpty()) {
            appCheck.installAppCheckProviderFactory(
                RecaptchaAppCheckProviderFactory.getInstance(siteKey)
            )
        }
    }
}
