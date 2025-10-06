package com.nouzen.siaprak.guru.fragment.home

import java.util.Date

/**
 * Model class for recent activities displayed in the teacher's home screen
 * Focused on report submissions and notifications
 */
data class RecentActivity(
    val id: String,
    val studentId: String,
    val studentName: String,
    val description: String,
    val timestamp: Date,
    val status: String,
    val type: String, // "report" or "notification"

    // Optional fields that could be useful for detailed view
    val title: String? = null,
    val content: String? = null
)