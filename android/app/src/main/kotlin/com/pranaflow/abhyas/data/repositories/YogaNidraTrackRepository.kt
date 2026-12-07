package com.pranaflow.abhyas.data.repositories

import com.pranaflow.abhyas.engine.player.YogaNidraPlayer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext

sealed interface YogaNidraTrackResolution {
    data class Ready(
        val localFilePath: String,
        val remoteUrl: String,
        val bucketMinutes: Int,
        val downloadedFresh: Boolean,
    ) : YogaNidraTrackResolution

    data class FallbackAmbient(
        val ambientAssetPath: String = AMBIENT_ASSET_PATH,
        val bucketMinutes: Int,
        val reason: String,
    ) : YogaNidraTrackResolution

    companion object {
        const val AMBIENT_ASSET_PATH = "audio/ambient/ambient_drone.mp3"
    }
}

/**
 * Downloads heavy Yoga Nidra MP3 audio tracks on demand from R2 CDN and stores them locally
 * under app internal files for offline playback on subsequent sessions.
 */
class YogaNidraTrackRepository(
    private val storageDir: File,
    private val baseUrl: String = YogaNidraPlayer.DEFAULT_CDN_BASE_URL,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val downloader: suspend (url: String, partFile: File, onProgress: (Float?) -> Unit) -> Unit = ::defaultHttpDownload,
) {
    private val downloadMutex = Mutex()

    fun remoteUrlFor(durationMinutes: Int): String {
        val bucket = YogaNidraPlayer.resolveBucketMinutes(durationMinutes)
        return "${baseUrl.trimEnd('/')}/yoga_nidra_${bucket}m.mp3"
    }

    fun targetFileFor(durationMinutes: Int): File {
        val bucket = YogaNidraPlayer.resolveBucketMinutes(durationMinutes)
        return File(storageDir, "yoga_nidra_${bucket}m.mp3")
    }

    fun localFileIfReady(durationMinutes: Int): File? {
        val file = targetFileFor(durationMinutes)
        return if (file.isFile && file.length() > 0L) file else null
    }

    fun downloadedTrackDurations(): Set<Int> =
        YogaNidraPlayer.AVAILABLE_TRACK_MINUTES.filterTo(linkedSetOf()) { mins ->
            localFileIfReady(mins) != null
        }

    suspend fun ensureTrack(
        durationMinutes: Int,
        onProgress: (Float?) -> Unit = {},
    ): YogaNidraTrackResolution = withContext(ioDispatcher) {
        val bucket = YogaNidraPlayer.resolveBucketMinutes(durationMinutes)
        val url = remoteUrlFor(bucket)

        localFileIfReady(bucket)?.let { cached ->
            onProgress(1f)
            return@withContext YogaNidraTrackResolution.Ready(
                localFilePath = cached.absolutePath,
                remoteUrl = url,
                bucketMinutes = bucket,
                downloadedFresh = false,
            )
        }

        downloadMutex.withLock {
            localFileIfReady(bucket)?.let { cached ->
                onProgress(1f)
                return@withLock YogaNidraTrackResolution.Ready(
                    localFilePath = cached.absolutePath,
                    remoteUrl = url,
                    bucketMinutes = bucket,
                    downloadedFresh = false,
                )
            }

            if (!storageDir.exists()) {
                storageDir.mkdirs()
            }
            val destFile = targetFileFor(bucket)
            val partFile = File(storageDir, "${destFile.name}.part")
            partFile.delete()

            return@withLock try {
                onProgress(null)
                downloader(url, partFile, onProgress)
                if (!partFile.isFile || partFile.length() <= 0L) {
                    partFile.delete()
                    YogaNidraTrackResolution.FallbackAmbient(
                        bucketMinutes = bucket,
                        reason = "Empty download response",
                    )
                } else {
                    if (destFile.exists()) destFile.delete()
                    if (!partFile.renameTo(destFile)) {
                        partFile.copyTo(destFile, overwrite = true)
                        partFile.delete()
                    }
                    onProgress(1f)
                    YogaNidraTrackResolution.Ready(
                        localFilePath = destFile.absolutePath,
                        remoteUrl = url,
                        bucketMinutes = bucket,
                        downloadedFresh = true,
                    )
                }
            } catch (ce: CancellationException) {
                partFile.delete()
                throw ce
            } catch (t: Throwable) {
                partFile.delete()
                YogaNidraTrackResolution.FallbackAmbient(
                    bucketMinutes = bucket,
                    reason = t.message?.takeIf { it.isNotBlank() } ?: "Offline or download unavailable",
                )
            }
        }
    }

    companion object {
        private suspend fun defaultHttpDownload(
            url: String,
            partFile: File,
            onProgress: (Float?) -> Unit,
        ) {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
            }
            try {
                conn.connect()
                val code = conn.responseCode
                if (code !in 200..299) {
                    throw IllegalStateException("HTTP $code")
                }
                val totalBytes = conn.contentLengthLong
                val buffer = ByteArray(16 * 1024)
                var downloaded = 0L
                conn.inputStream.use { input ->
                    FileOutputStream(partFile).use { output ->
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (totalBytes > 0L) {
                                onProgress((downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                            }
                        }
                        output.flush()
                    }
                }
            } finally {
                conn.disconnect()
            }
        }
    }
}
