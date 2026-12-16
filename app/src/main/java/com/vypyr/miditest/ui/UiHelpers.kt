package com.vypyr.miditest.ui

import android.content.Context
import android.graphics.drawable.GradientDrawable

object UiHelpers {
    fun dp(context: Context, value: Int): Int {
        return (value * context.resources.displayMetrics.density).toInt()
    }

    fun roundedBox(
        context: Context,
        fillColor: Int,
        strokeColor: Int,
        strokeDp: Int = 1,
        radiusDp: Int = 14
    ): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(fillColor)
            setStroke(dp(context, strokeDp), strokeColor)
            cornerRadius = dp(context, radiusDp).toFloat()
        }
    }

    fun circleDot(color: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(color)
        }
    }
}
