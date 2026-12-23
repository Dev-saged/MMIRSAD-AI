package ai.mirsad.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.Process
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

/** كلام جاهز للتشغيل: مقاطع نظيفة تُحضَّر أثناء النطق، و[lost] ما لم يصل إن انقطع المصدر في المنتصف. */
class Speech(val rate: Int, val chunks: Flow<ShortArray>, val lost: () -> String? = { null })

/**
 * مشغّل واحد لكل الأصوات: خيط بأولوية الصوت، لا يبدأ قبل أن تجهز أول جملة كاملة ومخزن نصف ثانية،
 * ويحضّر التالية أثناء التشغيل، ولا يغلق قبل أن تخرج آخر عينة من السماعة.
 */
class SpeechPlayer(context: Context) {
 private val thread = Executors.newSingleThreadExecutor { r ->
  Thread({ Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO); r.run() }, "mirsad-voice")
 }.asCoroutineDispatcher()
 private val manager = context.getSystemService(AudioManager::class.java)
 // «وسائط» لا «مساعد»: بعض الهواتف تعطي المساعد مستوى صوت منفصلاً قد يكون صفراً ولا تصله أزرار الصوت
 private val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
 @Volatile private var track: AudioTrack? = null

 /** يعيد عدد العينات التي خرجت فعلاً؛ صفر يعني أن المصدر لم يعطِ صوتاً. */
 suspend fun play(speech: Speech): Long = withContext(thread) {
  val rate = speech.rate
  val min = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
  val t = AudioTrack.Builder().setAudioAttributes(attributes)
   .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
   .setTransferMode(AudioTrack.MODE_STREAM).setBufferSizeInBytes(maxOf(min * 2, rate)).build()
  if (Build.VERSION.SDK_INT >= 31) t.setStartThresholdInFrames(minOf(t.bufferSizeInFrames, rate * 3 / 10))
  val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(attributes).build()
  track = t
  var written = 0L
  try {
   speech.chunks.buffer(2).flowOn(Dispatchers.Default).collect { pcm ->
    var off = 0
    if (written == 0L) {
     off = t.write(pcm, 0, pcm.size, AudioTrack.WRITE_NON_BLOCKING).coerceAtLeast(0)
     manager?.requestAudioFocus(focus)
     t.play()
    }
    while (off < pcm.size) {
     currentCoroutineContext().ensureActive()
     val n = t.write(pcm, off, minOf(pcm.size - off, rate / 10))
     if (n <= 0) break
     off += n
    }
    written += off
   }
   if (written > 0) {
    val left = written - (t.playbackHeadPosition.toLong() and 0xffffffffL)
    t.stop()
    delay(left.coerceAtLeast(0) * 1000 / rate + 120)
   }
   written
  } finally {
   runCatching { t.setVolume(0f); t.pause(); t.flush() }
   t.release()
   manager?.abandonAudioFocusRequest(focus)
   if (track === t) track = null
  }
 }

 /** مستوى صوت الوسائط على الصفر: سيتكلم ولن يسمعه أحد. */
 fun muted(): Boolean = manager?.getStreamVolume(AudioManager.STREAM_MUSIC) == 0

 /** إسكات فوري بلا طقطقة؛ الإغلاق يتم حين تُلغى المهمة. */
 fun mute() { runCatching { track?.setVolume(0f) } }
}
