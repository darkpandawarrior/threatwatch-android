package io.github.darkpandawarrior.threatwatch.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver

/** The manifest entry point for [ThreatsWidget]. The refresh job runs only while at least one widget is on a home screen. */
class ThreatsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ThreatsWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetRefresh.start(context)
    }

    override fun onDisabled(context: Context) {
        WidgetRefresh.stop(context)
        super.onDisabled(context)
    }
}
