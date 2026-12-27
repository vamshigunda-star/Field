package com.vamshi.field.domain.repository

/**
 * Whether the coach has already been shown the "Norms are a guide" card on Reports.
 *
 * The card appears on the first visit only; after that the explanation stays one tap away in
 * the Reports header, so it never becomes a disclaimer the coach scrolls past every time.
 */
interface ReportsHintPreferences {
    suspend fun isNormsCardSeen(): Boolean
    suspend fun setNormsCardSeen()
}
