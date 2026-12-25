package com.example.audio

import de.sciss.jump3r.mp3.BitStream
import de.sciss.jump3r.mp3.GainAnalysis
import de.sciss.jump3r.mp3.ID3Tag
import de.sciss.jump3r.mp3.Lame
import de.sciss.jump3r.mp3.LameGlobalFlags
import de.sciss.jump3r.mp3.MPEGMode
import de.sciss.jump3r.mp3.Presets
import de.sciss.jump3r.mp3.PsyModel
import de.sciss.jump3r.mp3.Quantize
import de.sciss.jump3r.mp3.QuantizePVT
import de.sciss.jump3r.mp3.Reservoir
import de.sciss.jump3r.mp3.Takehiro
import de.sciss.jump3r.mp3.VBRTag
import de.sciss.jump3r.mp3.VbrMode
import de.sciss.jump3r.mp3.Version
import de.sciss.jump3r.mpg.Common
import de.sciss.jump3r.mpg.Interface
import de.sciss.jump3r.mpg.MPGLib
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream

/**
 * Pure-JVM streaming MP3 encoder powered by Jump3r (LAME port) with zero javax.sound.sampled
 * dependency so it runs cleanly across all Android ABIs and streams 20,000+ words to disk.
 */
class StreamingMp3Encoder(
    outputFile: File,
    sampleRateHz: Int,
    bitrateKbps: Int,
    title: String,
    artist: String = "VoxForge Studio"
) : Closeable {
    private val lame = Lame()
    private val gfp: LameGlobalFlags
    private val outStream = FileOutputStream(outputFile)
    private var leftIntBuf = IntArray(8192)
    private var mp3OutBuf = ByteArray(16384 + 7200)
    private var closed = false

    init {
        val ga = GainAnalysis()
        val bs = BitStream()
        val p = Presets()
        val qupvt = QuantizePVT()
        val qu = Quantize()
        val vbr = VBRTag()
        val ver = Version()
        val id3 = ID3Tag()
        val rv = Reservoir()
        val tak = Takehiro()
        val psy = PsyModel()
        val mpg = MPGLib()
        val intf = Interface()
        val common = Common()

        lame.setModules(ga, bs, p, qupvt, qu, vbr, ver, id3, mpg)
        bs.setModules(ga, mpg, ver, vbr)
        id3.setModules(bs, ver)
        p.setModules(lame)
        qu.setModules(bs, rv, qupvt, tak)
        qupvt.setModules(tak, rv, psy)
        rv.setModules(bs)
        tak.setModules(qupvt)
        vbr.setModules(lame, bs, ver)
        mpg.setModules(intf, common)
        intf.setModules(vbr, common)

        gfp = lame.lame_init()
        gfp.num_channels = 1
        gfp.in_samplerate = sampleRateHz
        gfp.out_samplerate = sampleRateHz
        gfp.brate = bitrateKbps
        gfp.mode = MPEGMode.MONO
        gfp.VBR = VbrMode.vbr_off
        gfp.quality = 5 // Balanced speed/quality for long 20,000-word mobile renders
        gfp.bWriteVbrTag = false

        id3.id3tag_init(gfp)
        id3.id3tag_set_title(gfp, title.take(64))
        id3.id3tag_set_artist(gfp, artist.take(64))

        val rc = lame.lame_init_params(gfp)
        if (rc < 0) {
            runCatching { outStream.close() }
            throw IllegalStateException("MP3 encoder initialization failed (code $rc).")
        }
    }

    /**
     * Feeds 16-bit mono PCM samples into LAME (scaled by << 16 because jump3r multiplies by 1/65536f)
     * and writes encoded MP3 frames immediately to disk.
     */
    fun encodeMonoPcm(samples: ShortArray, sampleCount: Int) {
        if (closed || sampleCount <= 0) return

        var offset = 0
        val step = 4096
        while (offset < sampleCount) {
            val count = minOf(step, sampleCount - offset)
            if (leftIntBuf.size < count) {
                leftIntBuf = IntArray(count)
            }
            val neededMp3Size = (count * 5) / 4 + 7200
            if (mp3OutBuf.size < neededMp3Size) {
                mp3OutBuf = ByteArray(neededMp3Size)
            }

            for (i in 0 until count) {
                leftIntBuf[i] = samples[offset + i].toInt() shl 16
            }

            val encoded = lame.lame_encode_buffer_int(
                gfp,
                leftIntBuf,
                leftIntBuf,
                count,
                mp3OutBuf,
                0,
                mp3OutBuf.size
            )
            if (encoded < 0) {
                throw IllegalStateException("MP3 frame encoding error (code $encoded).")
            }
            if (encoded > 0) {
                outStream.write(mp3OutBuf, 0, encoded)
            }
            offset += count
        }
    }

    fun finish() {
        if (closed) return
        val flushed = lame.lame_encode_flush(gfp, mp3OutBuf, 0, mp3OutBuf.size)
        if (flushed > 0) {
            outStream.write(mp3OutBuf, 0, flushed)
        }
        outStream.flush()
        close()
    }

    override fun close() {
        if (closed) return
        closed = true
        runCatching { outStream.close() }
        runCatching { lame.lame_close(gfp) }
    }
}
