package io.github.filipbe.besave.settings.triallog

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import io.github.filipbe.besave.BuildConfig
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** The few texts in the log. They come from the makers of the phone and of the app. */
internal enum class BuildConstant(val value: String) {
    Version(BuildConfig.VERSION_NAME),
    Build(BuildConfig.BUILD_TYPE),
    Phone("${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}"),
}

/** In the order of Android's own numbers for them, see [ApplicationExitInfo]. */
@Suppress("unused")
private enum class ExitReason {
    Unknown, ExitSelf, Signaled, LowMemory, Crash, CrashNative, Anr, InitializationFailure, PermissionChange,
    ExcessiveResourceUsage, UserRequested, UserStopped, DependencyDied, Other, Freezer, PackageStateChange, PackageUpdated,
}

/** What the log says about the phone. */
internal class Phone(context: Context) {
    private val activities = context.getSystemService(ActivityManager::class.java)
    private val memory get() = ActivityManager.MemoryInfo().also(activities::getMemoryInfo)

    val freeMb get() = memory.availMem shr 20

    fun started() = Line(Event.Started)
        .withBuild(Fact.Version, BuildConstant.Version)
        .withBuild(Fact.Build, BuildConstant.Build)
        .withBuild(Fact.Phone, BuildConstant.Phone)
        .with(Fact.Android, Build.VERSION.SDK_INT)
        .with(Fact.MemoryMb, memory.totalMem shr 20)
        .with(Fact.FreeMb, freeMb)

    /** Why Android ended the app the last time, or null if it does not know. */
    fun lastExit(): Line? {
        val exit = activities.getHistoricalProcessExitReasons(null, 0, 1).firstOrNull() ?: return null
        return Line(Event.LastExit)
            .with(Fact.At, LocalDateTime.ofInstant(Instant.ofEpochMilli(exit.timestamp), ZoneId.systemDefault()))
            .with(Fact.Reason, ExitReason.entries.getOrNull(exit.reason) ?: ExitReason.Other)
            .with(Fact.Status, exit.status)
            .with(Fact.Importance, exit.importance)
            .with(Fact.UsedMb, exit.rss shr 10)
    }
}
