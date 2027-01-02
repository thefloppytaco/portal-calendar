package com.portal.calendar

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Encrypted backups of everything [ConfigBundle] exports: to the family's own
 * Google Drive on a schedule, or to a file. The last [BackupPlan.KEEP]
 * versions from this Portal are kept.
 */
object Backup {
    private const val EVERY = "backup_every"
    private const val KEY = "backup_key"          // iterations:salt:key, never the password
    private const val DEVICE = "backup_device"
    private const val SINCE = "backup_since"      // when the schedule was turned on
    private const val LAST_OK = "backup_last_ok"
    private const val LAST_HASH = "backup_last_hash"
    private const val ERROR = "backup_error"
    private const val JOB_ID = 8090
    private const val SAFETY = "before_restore.txt"
    private const val PENDING = "restore_pending.txt" // only there while a restore is unfinished
    private const val MIN_PASSWORD = 8

    /** This Portal's own backup setup: never exported, and kept across an import. */
    val PREFS = setOf(EVERY, KEY, DEVICE, SINCE, LAST_OK, LAST_HASH, ERROR)

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("config", Context.MODE_PRIVATE)
    private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)
    private fun every(ctx: Context) = prefs(ctx).getString(EVERY, "off") ?: "off"

    // ------------------------------------------------------------ settings

    @Synchronized // a running backup would put the old LAST_HASH back
    fun setPassword(ctx: Context, password: String) {
        if (password.length < MIN_PASSWORD)
            throw IllegalArgumentException("use at least $MIN_PASSWORD characters")
        val k = BackupCrypto.newKey(password)
        prefs(ctx).edit().putString(KEY, "${k.iterations}:${b64(k.salt)}:${b64(k.bytes)}")
            .remove(LAST_HASH) // the next run must re-encrypt even if nothing else changed
            .commit()
    }

    private fun key(ctx: Context): BackupCrypto.Key {
        val p = prefs(ctx).getString(KEY, null)?.split(":")
            ?: throw IllegalArgumentException("set a backup password first")
        return BackupCrypto.Key(Base64.decode(p[2], Base64.NO_WRAP), Base64.decode(p[1], Base64.NO_WRAP), p[0].toInt())
    }

    fun setEvery(ctx: Context, every: String) {
        val on = BackupPlan.every(every) > 0
        if (on) {
            key(ctx)
            if (!GoogleCal.hasDrive(ctx)) throw IllegalArgumentException("allow Google Drive access first")
        }
        prefs(ctx).edit().putString(EVERY, if (on) every else "off")
            .putLong(SINCE, System.currentTimeMillis()).remove(ERROR).commit()
        schedule(ctx)
    }

    /** An hourly look at whether a backup is due; Android keeps it across reboots. */
    fun schedule(ctx: Context) {
        val js = ctx.getSystemService(JobScheduler::class.java) ?: return
        if (BackupPlan.every(every(ctx)) <= 0) { js.cancel(JOB_ID); return }
        if (js.getPendingJob(JOB_ID) != null) return
        js.schedule(JobInfo.Builder(JOB_ID, ComponentName(ctx, BackupJob::class.java))
            .setPeriodic(3_600_000L).setPersisted(true)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).build())
    }

    // ------------------------------------------------------------ backing up

    fun sealed(ctx: Context): String = BackupCrypto.seal(ConfigBundle.export(ctx), key(ctx))

    private fun device(ctx: Context): String = prefs(ctx).getString(DEVICE, null)
        ?: UUID.randomUUID().toString().also { prefs(ctx).edit().putString(DEVICE, it).commit() }

    fun fileName(): String =
        "portalhub-" + SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.US).format(Date()) + ".phbackup"

    fun runIfDue(ctx: Context) {
        val now = System.currentTimeMillis()
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        if (BackupPlan.due(now, hour, prefs(ctx).getLong(LAST_OK, 0), BackupPlan.every(every(ctx))))
            runCatching { run(ctx) } // the reason is kept for the settings page
    }

    @Synchronized
    fun run(ctx: Context) {
        try {
            val key = key(ctx)
            val plain = ConfigBundle.export(ctx)
            val hash = b64(MessageDigest.getInstance("SHA-256").digest(plain.toByteArray()))
            val mine = DriveFiles.copies(ctx).filter { it.device == device(ctx) }
            // Identical nights would push the older, different versions out.
            val changed = mine.isEmpty() || hash != prefs(ctx).getString(LAST_HASH, null)
            if (changed) DriveFiles.upload(ctx, fileName(), device(ctx), BackupCrypto.seal(plain, key))
            // Saved before the cleanup: if that fails, the next run must not upload the same again.
            prefs(ctx).edit().putLong(LAST_OK, System.currentTimeMillis())
                .putString(LAST_HASH, hash).remove(ERROR).commit()
            if (changed) runCatching {
                val now = DriveFiles.copies(ctx).filter { it.device == device(ctx) }.map { it.id }
                BackupPlan.expired(now).forEach { id -> runCatching { DriveFiles.delete(ctx, id) } }
            }
        } catch (e: Exception) {
            prefs(ctx).edit().putString(ERROR, e.message ?: e.javaClass.simpleName).commit()
            throw e
        }
    }

    // ------------------------------------------------------------ restoring

    /** Restores a Drive copy or an uploaded file, keeping today's setup for [undo]. */
    @Synchronized
    fun restore(ctx: Context, driveId: String?, blob: String?, password: String) {
        if (FamilySync.isSpoke(ctx))
            throw IllegalArgumentException("this Portal copies its family data from your main Portal — restore the backup there instead")
        val sealed = driveId?.let { DriveFiles.download(ctx, it) } ?: blob
            ?: throw IllegalArgumentException("choose a backup first")
        replaceAll(ctx, BackupCrypto.open(sealed, password))
    }

    /** Goes back to the setup from before the last restore. A second undo reverses the first. */
    @Synchronized
    fun undo(ctx: Context) {
        val pending = File(ctx.filesDir, PENDING)
        if (pending.exists()) { // the last restore or undo stopped halfway: back to before it
            ConfigBundle.import(ctx, pending.readText(), exact = true)
            pending.delete()
            return
        }
        val f = File(ctx.filesDir, SAFETY)
        if (!f.exists()) throw IllegalArgumentException("there is no restore to undo")
        replaceAll(ctx, f.readText())
    }

    /**
     * Swaps the whole setup for [code]; the old one becomes the undo copy only
     * once that worked. Until then it waits in [PENDING], which a retry never
     * overwrites: by then the Portal may hold a mix of both setups.
     */
    private fun replaceAll(ctx: Context, code: String) {
        val pending = File(ctx.filesDir, PENDING)
        try {
            ConfigBundle.import(ctx, code, exact = true) {
                if (!pending.exists()) Data.writeRaw(ctx, PENDING, ConfigBundle.export(ctx))
            }
        } catch (e: Exception) {
            if (!pending.exists()) throw e // nothing was changed
            throw IllegalStateException("the restore stopped halfway (${e.message}) — try again, or go back with the button below", e)
        }
        pending.renameTo(File(ctx.filesDir, SAFETY))
    }

    /** When the setup [undo] would bring back was saved; 0 = nothing to undo. */
    private fun undoTime(ctx: Context): Long =
        listOf(PENDING, SAFETY).map { File(ctx.filesDir, it) }.firstOrNull { it.exists() }?.lastModified() ?: 0

    fun copiesJson(ctx: Context): String {
        val out = JSONArray()
        DriveFiles.copies(ctx).forEach {
            out.put(JSONObject().put("id", it.id).put("name", it.name).put("created", it.created)
                .put("thisPortal", it.device == device(ctx)))
        }
        return out.toString()
    }

    fun statusJson(ctx: Context): String {
        val p = prefs(ctx)
        val every = BackupPlan.every(every(ctx))
        val lastOk = p.getLong(LAST_OK, 0)
        return JSONObject().put("every", every(ctx)).put("hasPassword", p.contains(KEY))
            .put("google", GoogleCal.isConnected(ctx)).put("drive", GoogleCal.hasDrive(ctx))
            .put("lastOk", lastOk).put("error", p.getString(ERROR, "") ?: "")
            .put("overdue", BackupPlan.overdue(System.currentTimeMillis(), maxOf(lastOk, p.getLong(SINCE, 0)), every))
            .put("undoTime", undoTime(ctx)).toString()
    }
}

class BackupJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        Thread {
            Backup.runIfDue(this)
            jobFinished(params, false) // still due? the next hourly run tries again
        }.start()
        return true
    }

    override fun onStopJob(params: JobParameters) = false
}
