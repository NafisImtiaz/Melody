package com.melody.app.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

abstract class BaseMelodyWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        if (appWidgetIds.isEmpty()) return
        triggerAsyncRender(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle?
    ) {
        triggerAsyncRender(context)
    }

    private fun triggerAsyncRender(context: Context) {
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        providerScope.launch {
            try {
                MelodyWidgetRenderer.updateAllWidgetsNow(appContext)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private val providerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
