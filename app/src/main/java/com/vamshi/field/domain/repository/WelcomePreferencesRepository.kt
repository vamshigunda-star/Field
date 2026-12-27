package com.vamshi.field.domain.repository

/**
 * Whether this device has been through the first-launch Welcome introduction.
 *
 * Defaults to `false`, but the Welcome screen is only ever offered to a device with **no coach
 * account**: an account always opens the app directly, so a coach who updates Field never sees
 * it. The auth gate also records it as seen whenever an account opens, so a later slow or failed
 * start can't fall back to the introduction for someone already set up.
 */
interface WelcomePreferencesRepository {
    suspend fun isWelcomeCompleted(): Boolean
    suspend fun setWelcomeCompleted()
}
