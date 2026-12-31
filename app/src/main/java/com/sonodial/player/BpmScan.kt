package com.sonodial.player

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.nio.ByteOrder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Decodes one minute from the middle of a song and looks for its beat. */
object BpmScan {
    private const val SECONDS = 60

    suspend fun of(context: Context, t: Track): Int = withContext(Dispatchers.Default) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, t.uri, null)
            val i = (0 until extractor.trackCount).firstOrNull { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true }
                ?: return@withContext 0
            extractor.selectTrack(i)
            val format = extractor.getTrackFormat(i)
            if (t.durationMs > SECONDS * 1000) extractor.seekTo((t.durationMs - SECONDS * 1000) * 500, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            val c = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            codec = c
            c.configure(format, null, null, 0)
            c.start()
            var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var encoding = AudioFormat.ENCODING_PCM_16BIT
            var step = maxOf(1, rate / 22050)
            var out = FloatArray(rate / step * SECONDS)
            var n = 0
            var sum = 0f
            var held = 0
            val info = MediaCodec.BufferInfo()
            var fed = false
            while (n < out.size) {
                ensureActive()
                if (!fed) {
                    val b = c.dequeueInputBuffer(10_000)
                    if (b >= 0) {
                        val size = extractor.readSampleData(c.getInputBuffer(b)!!, 0)
                        if (size < 0) {
                            c.queueInputBuffer(b, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            fed = true
                        } else {
                            c.queueInputBuffer(b, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val o = c.dequeueOutputBuffer(info, 10_000)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val f = c.outputFormat
                    rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    if (f.containsKey(MediaFormat.KEY_PCM_ENCODING)) encoding = f.getInteger(MediaFormat.KEY_PCM_ENCODING)
                    step = maxOf(1, rate / 22050)
                    if (n == 0) out = FloatArray(rate / step * SECONDS)
                } else if (o >= 0) {
                    val buffer = c.getOutputBuffer(o)!!.order(ByteOrder.nativeOrder())
                    buffer.position(info.offset).limit(info.offset + info.size)
                    val float = encoding == AudioFormat.ENCODING_PCM_FLOAT
                    if (!float && encoding != AudioFormat.ENCODING_PCM_16BIT) return@withContext 0
                    val frame = channels * if (float) 4 else 2
                    while (buffer.remaining() >= frame && n < out.size) {
                        var v = 0f
                        for (k in 0 until channels) v += if (float) buffer.getFloat() else buffer.getShort() / 32768f
                        sum += v / channels
                        if (++held == step) {
                            out[n++] = sum / step
                            sum = 0f
                            held = 0
                        }
                    }
                    c.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
            }
            detectBpm(out.copyOf(n), rate / step, t.genre)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            0
        } finally {
            try {
                codec?.release()
            } finally {
                extractor.release()
            }
        }
    }
}
