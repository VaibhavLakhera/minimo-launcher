package com.minimo.launcher.widgets

import android.annotation.SuppressLint
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.ViewConfiguration
import kotlin.math.abs

class MinimoAppWidgetHost(
    context: Context,
    private val onWidgetRemoved: (appWidgetId: Int) -> Unit,
    private val onProviderUpdated: (appWidgetId: Int) -> Unit,
    private val onProvidersUpdated: () -> Unit
) : AppWidgetHost(context, HOST_ID) {
    override fun onCreateView(
        context: Context,
        appWidgetId: Int,
        appWidget: AppWidgetProviderInfo?
    ): AppWidgetHostView = MinimoAppWidgetHostView(context)

    // Its app was uninstalled, or dropped this widget.
    override fun onAppWidgetRemoved(appWidgetId: Int) = onWidgetRemoved(appWidgetId)

    // Its app was updated.
    override fun onProviderChanged(appWidgetId: Int, appWidget: AppWidgetProviderInfo?) {
        super.onProviderChanged(appWidgetId, appWidget)
        onProviderUpdated(appWidgetId)
    }

    override fun onProvidersChanged() = onProvidersUpdated()

    /** Lets go of the views, which would keep their closed activity in memory. */
    public override fun clearViews() = super.clearViews()

    private companion object {
        // Identifies Minimo's widgets to the system. Changing it would lose every added widget.
        const val HOST_ID = 1
    }
}

/**
 * Reports long presses anywhere on the widget, over its buttons and lists too, without getting in
 * the way of its taps and scrolls.
 */
class MinimoAppWidgetHostView(context: Context) : AppWidgetHostView(context) {
    var onWidgetLongPress: (() -> Unit)? = null

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var longPressed = false

    private val longPressCheck = Runnable {
        longPressed = true
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        onWidgetLongPress?.invoke()
    }

    // The grid already leaves a gap around each widget. The system's padding would come on top.
    override fun setAppWidget(appWidgetId: Int, info: AppWidgetProviderInfo?) {
        super.setAppWidget(appWidgetId, info)
        setPadding(0, 0, 0, 0)
    }

    // Once the long press is taken, the widget's own views get a cancel instead of a tap.
    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        trackLongPress(event)
        return longPressed
    }

    // Reached when none of the widget's views want the touch. Claimed all the same, or a long
    // press on such a spot would open Settings as if it was empty space.
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        trackLongPress(event)
        return true
    }

    // One of the widget's views started scrolling or dragging.
    override fun requestDisallowInterceptTouchEvent(disallowIntercept: Boolean) {
        if (disallowIntercept) removeCallbacks(longPressCheck)
        super.requestDisallowInterceptTouchEvent(disallowIntercept)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(longPressCheck)
        super.onDetachedFromWindow()
    }

    private fun trackLongPress(event: MotionEvent) {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                longPressed = false
                downX = event.x
                downY = event.y
                removeCallbacks(longPressCheck)
                postDelayed(longPressCheck, ViewConfiguration.getLongPressTimeout().toLong())
            }

            MotionEvent.ACTION_MOVE ->
                if (abs(event.x - downX) > touchSlop || abs(event.y - downY) > touchSlop) {
                    removeCallbacks(longPressCheck)
                }

            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL,
            MotionEvent.ACTION_POINTER_DOWN -> removeCallbacks(longPressCheck)
        }
    }
}
