package com.example.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max

object MediaUtils {
    private const val TAG = "MediaUtils"
    private const val MAX_DIM_PX = 720
    private const val MAX_BASE64_CHARS = 320_000

    suspend fun compressUriToBase64(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val bitmap = decodeSampledBitmap(context, uri) ?: return@withContext null
            compressBitmapToBase64(bitmap)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to compress image uri", e)
            null
        }
    }

    suspend fun decodeUriToBitmap(context: Context, uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        try {
            decodeSampledBitmap(context, uri)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decode bitmap", e)
            null
        }
    }

    private fun decodeSampledBitmap(context: Context, uri: Uri): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        val maxSide = max(boundsOpts.outWidth, boundsOpts.outHeight)
        var sampleSize = 1
        while (maxSide / sampleSize > MAX_DIM_PX * 2) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return null

        val scale = MAX_DIM_PX.toFloat() / max(raw.width, raw.height).coerceAtLeast(1)
        return if (scale < 1f) {
            val w = (raw.width * scale).toInt().coerceAtLeast(1)
            val h = (raw.height * scale).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(raw, w, h, true).also {
                if (it != raw) raw.recycle()
            }
        } else {
            raw
        }
    }

    fun compressBitmapToBase64(bitmap: Bitmap): String? {
        var quality = 75
        val out = ByteArrayOutputStream()
        while (quality >= 30) {
            out.reset()
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            val encoded = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            if (encoded.length <= MAX_BASE64_CHARS) {
                return encoded
            }
            quality -= 15
        }
        return null
    }

    fun decodeBase64ToBytes(base64: String?): ByteArray? {
        if (base64.isNullOrBlank()) return null
        return try {
            val clean = base64.substringAfter("base64,", base64)
            Base64.decode(clean, Base64.DEFAULT)
        } catch (_: Exception) {
            null
        }
    }

    fun decodeBase64ToBitmap(base64: String?): Bitmap? {
        val bytes = decodeBase64ToBytes(base64) ?: return null
        return try {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        }
    }
}

class VoiceAudioController(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var player: MediaPlayer? = null
    private var currentFile: File? = null
    private var startTimeMs: Long = 0L

    fun startRecording(): Boolean {
        return try {
            stopRecording()
            val file = File(context.cacheDir, "voice_${System.currentTimeMillis()}.m4a")
            currentFile = file
            val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            rec.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(16000)
                setAudioEncodingBitRate(32000)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
            recorder = rec
            startTimeMs = System.currentTimeMillis()
            true
        } catch (e: Exception) {
            Log.e("VoiceAudio", "Failed to start recording", e)
            false
        }
    }

    fun stopRecording(): Pair<File?, Long> {
        val durationSec = ((System.currentTimeMillis() - startTimeMs) / 1000L).coerceIn(1L, 600L)
        return try {
            recorder?.apply {
                stop()
                release()
            }
            recorder = null
            currentFile to durationSec
        } catch (e: Exception) {
            Log.e("VoiceAudio", "Failed to stop recording", e)
            recorder?.release()
            recorder = null
            null to 0L
        }
    }

    fun playVoiceUri(uriString: String, onCompleted: () -> Unit) {
        try {
            stopPlayback()
            val mp = MediaPlayer().apply {
                setDataSource(uriString)
                setOnCompletionListener {
                    onCompleted()
                }
                setOnErrorListener { _, _, _ ->
                    onCompleted()
                    true
                }
                prepareAsync()
                setOnPreparedListener { start() }
            }
            player = mp
        } catch (e: Exception) {
            Log.e("VoiceAudio", "Playback failed", e)
            onCompleted()
        }
    }

    fun stopPlayback() {
        try {
            player?.stop()
        } catch (_: Exception) {
        }
        try {
            player?.release()
        } catch (_: Exception) {
        }
        player = null
    }
}
