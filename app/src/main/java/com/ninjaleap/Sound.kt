package com.ninjaleap

import android.content.Context
import android.media.MediaPlayer
import android.media.SoundPool

class Sound(c: Context) {
    private val pool = SoundPool.Builder().setMaxStreams(6).build()
    val jump = pool.load(c, R.raw.jump, 1)
    val slash = pool.load(c, R.raw.slash, 1)
    val hit = pool.load(c, R.raw.hit, 1)
    val coin = pool.load(c, R.raw.coin, 1)
    val win = pool.load(c, R.raw.win, 1)
    private val music = MediaPlayer.create(c, R.raw.music)?.apply { isLooping = true; setVolume(.35f, .35f) }
    fun play(id: Int) { pool.play(id, 1f, 1f, 1, 0, 1f) }
    fun resume() { music?.start() }
    fun pause() { music?.pause() }
    fun release() { music?.release(); pool.release() }
}
