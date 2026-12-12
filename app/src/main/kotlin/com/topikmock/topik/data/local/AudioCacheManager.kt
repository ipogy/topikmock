package com.topikmock.topik.data.local

import android.content.Context
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Manages cached WAV/MP3 audio files and silent PCM WAV pause clips with LRU storage
 * quota enforcement.
 */
@Suppress("TooManyFunctions")
class AudioCacheManager(private val context: Context) {
    private val mediaRoot: File
        get() = File(context.filesDir, MEDIA_DIR).apply { mkdirs() }

    private val silenceRoot: File
        get() = File(mediaRoot, SILENCE_DIR).apply { mkdirs() }

    suspend fun saveAudioWav(
        sessionId: String,
        fileName: String,
        wavBytes: ByteArray,
        rawPcmSampleRateHz: Int = SAMPLE_RATE
    ): String = withContext(Dispatchers.IO) {
        val sessionDir = File(mediaRoot, sessionId).apply { mkdirs() }
        val normalized = ensureWavHeader(wavBytes, rawPcmSampleRateHz)
        val target = File(sessionDir, fileName)
        target.writeBytes(normalized)
        target.absolutePath
    }

    suspend fun saveAudioFile(
        sessionId: String,
        fileName: String,
        audioBytes: ByteArray,
        rawPcmSampleRateHz: Int = SAMPLE_RATE
    ): String = withContext(Dispatchers.IO) {
        val sessionDir = File(mediaRoot, sessionId).apply { mkdirs() }
        val payload = if (fileName.endsWith(".mp3", ignoreCase = true)) {
            audioBytes
        } else {
            ensureWavHeader(audioBytes, rawPcmSampleRateHz)
        }
        val target = File(sessionDir, fileName)
        target.writeBytes(payload)
        target.absolutePath
    }

    fun findExistingFile(sessionId: String, exactFileName: String): String? {
        val file = File(File(mediaRoot, sessionId), exactFileName)
        return file.takeIf { it.exists() && it.length() > 0L }?.absolutePath
    }

    fun findExistingAudioWithPrefix(sessionId: String, prefix: String): List<String> {
        val dir = File(mediaRoot, sessionId)
        return if (!dir.exists()) {
            emptyList()
        } else {
            dir.listFiles().orEmpty()
                .filter { it.isFile && it.name.startsWith(prefix) && it.length() > 0L }
                .sortedBy { it.name }
                .map { it.absolutePath }
        }
    }

    suspend fun saveImageFile(sessionId: String, fileName: String, imageBytes: ByteArray): String =
        withContext(Dispatchers.IO) {
            val sessionDir = File(mediaRoot, sessionId).apply { mkdirs() }
            val target = File(sessionDir, fileName)
            target.writeBytes(imageBytes)
            target.absolutePath
        }

    /** Returns a valid 24kHz 16-bit mono silent WAV file for deterministic TOPIK listening pauses. */
    suspend fun getOrCreateSilenceWav(seconds: Int): String = withContext(Dispatchers.IO) {
        val safeSeconds = seconds.coerceIn(1, MAX_PAUSE_SECONDS)
        val file = File(silenceRoot, "silence_${safeSeconds}s.wav")
        if (!file.exists()) {
            val sampleCount = SAMPLE_RATE * safeSeconds
            val pcmBytes = ByteArray(sampleCount * BYTES_PER_SAMPLE)
            file.writeBytes(wrapPcmAsWav(pcmBytes, SAMPLE_RATE))
        }
        file.absolutePath
    }

    suspend fun getUsedCacheMb(): Int = withContext(Dispatchers.IO) {
        val totalBytes = calculateDirectoryBytes(mediaRoot)
        ((totalBytes + BYTES_PER_MB - 1) / BYTES_PER_MB).toInt()
    }

    suspend fun clearAllAudio(activeSessionId: String? = null) = withContext(Dispatchers.IO) {
        mediaRoot.listFiles().orEmpty().forEach { entry ->
            if (entry.name != SILENCE_DIR && entry.name != activeSessionId) {
                entry.deleteRecursively()
            }
        }
    }

    suspend fun enforceLimitMb(limitMb: Int, activeSessionId: String?) = withContext(Dispatchers.IO) {
        val maxBytes = limitMb.toLong() * BYTES_PER_MB
        var currentBytes = calculateDirectoryBytes(mediaRoot)
        val sessionDirs = mediaRoot.listFiles().orEmpty()
            .filter { it.isDirectory && it.name != SILENCE_DIR && it.name != activeSessionId }
            .sortedBy { it.lastModified() }

        for (dir in sessionDirs) {
            if (currentBytes > maxBytes) {
                val dirSize = calculateDirectoryBytes(dir)
                dir.deleteRecursively()
                currentBytes -= dirSize
            }
        }
    }

    private fun calculateDirectoryBytes(file: File): Long = when {
        !file.exists() -> 0L
        file.isFile -> file.length()
        else -> file.listFiles().orEmpty().sumOf { calculateDirectoryBytes(it) }
    }

    internal fun ensureWavHeader(rawOrWav: ByteArray, sampleRateHz: Int = SAMPLE_RATE): ByteArray {
        val isRiff = rawOrWav.size >= WAV_HEADER_SIZE &&
            rawOrWav[0] == 'R'.code.toByte() &&
            rawOrWav[1] == 'I'.code.toByte() &&
            rawOrWav[2] == 'F'.code.toByte() &&
            rawOrWav[3] == 'F'.code.toByte()
        return if (isRiff) rawOrWav else wrapPcmAsWav(rawOrWav, sampleRateHz)
    }

    private fun wrapPcmAsWav(pcm: ByteArray, sampleRateHz: Int): ByteArray {
        val byteRate = sampleRateHz * CHANNELS * BYTES_PER_SAMPLE
        val totalDataLen = pcm.size + WAV_HEADER_SUBCHUNK_OFFSET
        val buffer = ByteBuffer.allocate(WAV_HEADER_SIZE + pcm.size).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put("RIFF".toByteArray(Charsets.US_ASCII))
        buffer.putInt(totalDataLen)
        buffer.put("WAVE".toByteArray(Charsets.US_ASCII))
        buffer.put("fmt ".toByteArray(Charsets.US_ASCII))
        buffer.putInt(PCM_FMT_SIZE)
        buffer.putShort(PCM_FORMAT_CODE.toShort())
        buffer.putShort(CHANNELS.toShort())
        buffer.putInt(sampleRateHz)
        buffer.putInt(byteRate)
        buffer.putShort((CHANNELS * BYTES_PER_SAMPLE).toShort())
        buffer.putShort(BITS_PER_SAMPLE.toShort())
        buffer.put("data".toByteArray(Charsets.US_ASCII))
        buffer.putInt(pcm.size)
        buffer.put(pcm)
        return buffer.array()
    }

    companion object {
        const val SAMPLE_RATE_24K = 24_000
        const val SAMPLE_RATE_44K = 44_100
        private const val MEDIA_DIR = "exam_media"
        private const val SILENCE_DIR = "_silence"
        private const val SAMPLE_RATE = SAMPLE_RATE_24K
        private const val CHANNELS = 1
        private const val BITS_PER_SAMPLE = 16
        private const val BYTES_PER_SAMPLE = BITS_PER_SAMPLE / 8
        private const val WAV_HEADER_SIZE = 44
        private const val WAV_HEADER_SUBCHUNK_OFFSET = 36
        private const val PCM_FMT_SIZE = 16
        private const val PCM_FORMAT_CODE = 1
        private const val MAX_PAUSE_SECONDS = 15
        private const val BYTES_PER_MB = 1024L * 1024L
    }
}
