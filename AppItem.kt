package com.boost.game

import android.graphics.drawable.Drawable

data class AppItem(
    val packageName: String,
    val label: String,
    val icon: Drawable,
    var isSelected: Boolean = false,
    var isProtected: Boolean = false
)
