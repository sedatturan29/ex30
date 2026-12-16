package com.ex30.track.app

import android.content.Context
import com.ex30.track.timing.*
import com.ex30.track.timing.Retention
import java.io.File
import java.util.concurrent.Executors
import kotlinx.coroutines.asCoroutineDispatcher
import java.util.Locale

internal fun sizeText(n: Long) = when {
    n < 1024 -> "$n B"
    n < 1048576 -> "%.1f KB".format(Locale.ROOT,n/1024.0)
    else -> "%.2f MB".format(Locale.ROOT,n/1048576.0)
}

internal object Library {
    val io = Executors.newSingleThreadExecutor()
    val dispatcher = io.asCoroutineDispatcher()
    fun folder(ctx: Context) = File(ctx.noBackupFilesDir,"sessions")
    fun policy(ctx: Context): Retention {
        val name = ctx.getSharedPreferences("track",0).getString("retention",null)
        return Retention.entries.firstOrNull { it.name == name } ?: Retention.NEVER
    }
    @Volatile var active: File? = null
    fun clean(ctx: Context) = TrackArchive.clean(folder(ctx),policy(ctx),active)
}

// One ordered queue for writes, final flush, expiry and reads. No shared storage.
internal class Journal(ctx: Context, id: String, source: Source) {
    private val file = File(Library.folder(ctx), "${System.currentTimeMillis()}_${id}_${source.name}.trk")
    private var stream: java.io.BufferedOutputStream? = null
    @Volatile var bytes = 0L
        private set
    @Volatile var failed = false
        private set
    private var flushed = -1000L
    init {
        Library.active = file
        Library.io.execute {
            runCatching {
                file.parentFile?.mkdirs()
                check(file.createNewFile())
                stream = file.outputStream().buffered()
            }.onFailure { failed = true }
        }
    }
    fun write(frame: Frame, events: List<RunResult>) {
        Library.io.execute {
            if (!failed) runCatching {
                val out = checkNotNull(stream)
                val data = buildString {
                    appendLine(frame.line())
                    events.forEach { appendLine(it.line(frame.ms)) }
                }.toByteArray()
                out.write(data)
                if (frame.ms - flushed >= 1000 || events.isNotEmpty()) { out.flush(); flushed = frame.ms }
                bytes += data.size
            }.onFailure { failed = true }
        }
    }
    fun close() {
        Library.io.execute {
            runCatching { stream?.close() }.onFailure { failed = true }
            if (file.length() == 0L) file.delete()
            if (Library.active == file) Library.active = null
        }
    }
}

// Periodic Android maintenance, also checked on launch in case the OS defers the job.
class ArchiveCleanup : android.app.job.JobService() {
    override fun onStartJob(params: android.app.job.JobParameters): Boolean {
        Library.io.execute {
            try { Library.clean(applicationContext) } finally { jobFinished(params,false) }
        }
        return true
    }
    override fun onStopJob(params: android.app.job.JobParameters) = true

    companion object {
        fun schedule(ctx: Context) {
            val scheduler=ctx.getSystemService(android.app.job.JobScheduler::class.java) ?: return
            val id=3008
            if (Library.policy(ctx)==Retention.NEVER) { scheduler.cancel(id); return }
            if (scheduler.getPendingJob(id)!=null) return
            val service=android.content.ComponentName(ctx, ArchiveCleanup::class.java)
            scheduler.schedule(android.app.job.JobInfo.Builder(id,service)
                .setPeriodic(24L*60*60*1000).setPersisted(true).build())
        }
    }
}
