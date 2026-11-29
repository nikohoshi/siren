package com.metrolist.shared

/**
 * Features that Siren ships switched off. Both rely on services run by other projects
 * (Metrolist's Discord application and a community Listen Together server), which Siren
 * does not operate or have permission to use.
 */
object SirenFeatures {
    const val DISCORD = false
    const val LISTEN_TOGETHER = false

    /** Metrolist's crash reporting sends to Metrolist's own Sentry project, so Siren ships without it. */
    const val CRASH_REPORTING = false
}
