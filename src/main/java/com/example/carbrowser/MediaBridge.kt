package com.example.carbrowser

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.webkit.JavascriptInterface
import android.webkit.WebView

/**
 * Connects the web page's <video> element to an Android MediaSession so the car's
 * steering-wheel media buttons (play/pause, next, previous) control playback.
 *
 *  Next      -> skip forward SEEK_FORWARD_S seconds
 *  Previous  -> skip back    SEEK_BACK_S seconds
 */
class MediaBridge(context: Context, private val webView: WebView) {

    companion object {
        const val SEEK_FORWARD_S = 30
        const val SEEK_BACK_S = 10

        val INJECT_JS = """
(function () {
  if (window.__carInit) return;
  window.__carInit = true;
  function pick() {
    var vs = document.getElementsByTagName('video');
    var best = null;
    for (var i = 0; i < vs.length; i++) {
      var v = vs[i];
      if (!v.paused && !v.ended) return v;
      if (!best || (v.duration || 0) > (best.duration || 0)) best = v;
    }
    return best;
  }
  window.__car = {
    play: function () { var v = pick(); if (v) v.play(); },
    pause: function () { var v = pick(); if (v) v.pause(); },
    seekBy: function (s) {
      var v = pick(); if (!v) return;
      var t = v.currentTime + s;
      var d = isFinite(v.duration) ? v.duration : t;
      v.currentTime = Math.max(0, Math.min(d, t));
    },
    seekTo: function (s) { var v = pick(); if (v) v.currentTime = s; }
  };
  var last = 0;
  function report(force) {
    var now = Date.now();
    if (!force && now - last < 1000) return;
    last = now;
    var v = pick();
    if (!v) { CarBridge.onNoVideo(); return; }
    CarBridge.onVideo(!v.paused && !v.ended, (v.currentTime || 0) * 1000,
      (isFinite(v.duration) ? v.duration : 0) * 1000, document.title || '');
  }
  ['play', 'playing', 'pause', 'ended', 'seeked', 'loadedmetadata', 'durationchange'].forEach(function (e) {
    document.addEventListener(e, function (ev) {
      if (ev.target && ev.target.tagName === 'VIDEO') report(true);
    }, true);
  });
  document.addEventListener('timeupdate', function (ev) {
    if (ev.target && ev.target.tagName === 'VIDEO') report(false);
  }, true);
})();
"""
    }

    private val main = Handler(Looper.getMainLooper())
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val session = MediaSession(context, "CarBrowser")
    private var focus: AudioFocusRequest? = null

    private var hasVideo = false
    private var playing = false
    private var posMs = 0L
    private var durMs = 0L
    private var title = ""

    init {
        session.setCallback(object : MediaSession.Callback() {
            override fun onPlay() { js("play()") }
            override fun onPause() { js("pause()") }
            override fun onStop() { js("pause()") }
            override fun onSkipToNext() { js("seekBy($SEEK_FORWARD_S)") }
            override fun onSkipToPrevious() { js("seekBy(-$SEEK_BACK_S)") }
            override fun onFastForward() { js("seekBy($SEEK_FORWARD_S)") }
            override fun onRewind() { js("seekBy(-$SEEK_BACK_S)") }
            override fun onSeekTo(pos: Long) { js("seekTo(" + (pos / 1000.0) + ")") }
        }, main)
        publish(true)
    }

    private fun js(call: String) {
        webView.evaluateJavascript("window.__car && window.__car.$call;", null)
    }

    fun inject() = webView.evaluateJavascript(INJECT_JS, null)
    fun pauseVideo() = js("pause()")
    fun activate() { session.isActive = true }
    fun deactivate() { session.isActive = false; abandonFocus() }

    fun release() {
        abandonFocus()
        session.release()
    }

    // ---- called from the page (JavaScript thread) ----

    @JavascriptInterface
    fun onVideo(isPlaying: Boolean, positionMs: Double, durationMs: Double, pageTitle: String?) {
        main.post {
            val newTitle = pageTitle ?: ""
            val metaChanged = !hasVideo || newTitle != title || durationMs.toLong() != durMs
            hasVideo = true
            playing = isPlaying
            posMs = positionMs.toLong()
            durMs = durationMs.toLong()
            title = newTitle
            if (isPlaying) requestFocus()
            publish(metaChanged)
        }
    }

    @JavascriptInterface
    fun onNoVideo() {
        main.post {
            if (hasVideo) {
                hasVideo = false
                playing = false
                abandonFocus()
                publish(true)
            }
        }
    }

    // ---- internals ----

    private fun publish(updateMetadata: Boolean) {
        val actions = PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
            PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_STOP or
            PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or
            PlaybackState.ACTION_FAST_FORWARD or PlaybackState.ACTION_REWIND or
            PlaybackState.ACTION_SEEK_TO
        val state = when {
            !hasVideo -> PlaybackState.STATE_NONE
            playing -> PlaybackState.STATE_PLAYING
            else -> PlaybackState.STATE_PAUSED
        }
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(actions)
                .setState(state, posMs, if (playing) 1f else 0f, SystemClock.elapsedRealtime())
                .build()
        )
        if (updateMetadata) {
            session.setMetadata(
                MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, title.ifBlank { "Video" })
                    .putString(MediaMetadata.METADATA_KEY_ARTIST, "Car Browser")
                    .putLong(MediaMetadata.METADATA_KEY_DURATION, durMs)
                    .build()
            )
        }
    }

    private fun requestFocus() {
        if (focus != null) return
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                    .build()
            )
            .setOnAudioFocusChangeListener { change ->
                if (change == AudioManager.AUDIOFOCUS_LOSS ||
                    change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
                ) js("pause()")
            }
            .build()
        focus = req
        audio.requestAudioFocus(req)
    }

    private fun abandonFocus() {
        focus?.let { audio.abandonAudioFocusRequest(it) }
        focus = null
    }
}
