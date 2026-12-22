package com.beats.app.audio

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max

/** Reads a finished MP3 and works out how tall each waveform bar should be. */
object WaveformExtractor {

    private const val FRAMES_PER_CHUNK = 2048

    fun flat(buckets: Int): List<Float> = List(buckets) { 0.3f }

    fun extract(path: String, buckets: Int = 96): List<Float> {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(path)
            var trackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val candidate = extractor.getTrackFormat(i)
                val mime = candidate.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    trackIndex = i
                    format = candidate
                    break
                }
            }
            if (trackIndex < 0 || format == null) return flat(buckets)
            extractor.selectTrack(trackIndex)

            val mime = format.getString(MediaFormat.KEY_MIME) ?: return flat(buckets)
            val decoder = MediaCodec.createDecoderByType(mime)
            codec = decoder
            decoder.configure(format, null, null, 0)
            decoder.start()

            var channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else {
                2
            }
            val info = MediaCodec.BufferInfo()
            val chunkPeaks = ArrayList<Float>()
            var chunkMax = 0
            var chunkCount = 0
            var inputDone = false
            var outputDone = false
            val deadline = System.nanoTime() + 45_000_000_000L

            while (!outputDone && System.nanoTime() < deadline) {
                if (!inputDone) {
                    val inputIndex = decoder.dequeueInputBuffer(10_000)
                    if (inputIndex >= 0) {
                        val inputBuffer = decoder.getInputBuffer(inputIndex)
                        val size = if (inputBuffer != null) extractor.readSampleData(inputBuffer, 0) else -1
                        if (size < 0) {
                            decoder.queueInputBuffer(inputIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            decoder.queueInputBuffer(inputIndex, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                val outputIndex = decoder.dequeueOutputBuffer(info, 10_000)
                if (outputIndex >= 0) {
                    val outputBuffer = decoder.getOutputBuffer(outputIndex)
                    if (outputBuffer != null && info.size > 0) {
                        outputBuffer.position(info.offset)
                        outputBuffer.limit(info.offset + info.size)
                        val samples = outputBuffer.order(ByteOrder.nativeOrder()).asShortBuffer()
                        val samplesPerChunk = FRAMES_PER_CHUNK * max(channels, 1)
                        while (samples.hasRemaining()) {
                            val value = abs(samples.get().toInt())
                            if (value > chunkMax) chunkMax = value
                            chunkCount++
                            if (chunkCount >= samplesPerChunk) {
                                chunkPeaks.add(chunkMax / 32768f)
                                chunkMax = 0
                                chunkCount = 0
                            }
                        }
                    }
                    decoder.releaseOutputBuffer(outputIndex, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outputDone = true
                } else if (outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val newFormat = decoder.outputFormat
                    if (newFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        channels = newFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    }
                }
            }
            if (chunkCount > 0) chunkPeaks.add(chunkMax / 32768f)
            if (chunkPeaks.isEmpty()) return flat(buckets)
            return normalize(pool(chunkPeaks, buckets))
        } catch (e: Exception) {
            return flat(buckets)
        } finally {
            try {
                codec?.stop()
            } catch (_: Exception) {
            }
            try {
                codec?.release()
            } catch (_: Exception) {
            }
            extractor.release()
        }
    }

    private fun pool(values: List<Float>, buckets: Int): List<Float> {
        if (values.size <= buckets) {
            return List(buckets) { i -> values[(i * values.size / buckets).coerceIn(0, values.size - 1)] }
        }
        return List(buckets) { i ->
            val from = i * values.size / buckets
            val to = max(from + 1, (i + 1) * values.size / buckets)
            var peak = 0f
            for (j in from until to) peak = max(peak, values[j])
            peak
        }
    }

    private fun normalize(values: List<Float>): List<Float> {
        val top = values.maxOrNull() ?: 0f
        if (top <= 0f) return flat(values.size)
        return values.map { (it / top).coerceIn(0f, 1f) }
    }

    fun durationSeconds(path: String): Int? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(path)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.let { (it / 1000).toInt() }
        } catch (e: Exception) {
            null
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }
}
