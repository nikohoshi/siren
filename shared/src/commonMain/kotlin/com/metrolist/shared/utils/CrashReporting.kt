package com.metrolist.shared.utils

import com.metrolist.shared.BuildConfig
import com.metrolist.shared.SirenFeatures

fun isCrashReportingAvailable(appVersion: String = BuildConfig.APP_VERSION): Boolean = SirenFeatures.CRASH_REPORTING && '+' !in appVersion
