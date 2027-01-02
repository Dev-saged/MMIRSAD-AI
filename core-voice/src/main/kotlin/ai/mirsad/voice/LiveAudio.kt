package ai.mirsad.voice

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.math.sqrt

/**
 * صوت المحادثة اللحظية: ميكروفون بمسار المكالمات (كاتم الصدى والضجيج) وتشغيل متدفق للرد.
 * يسمعك وهو يتكلم، فتقاطعه فيتوقف فوراً.
 */
class LiveAudio(context: Context) {
 private val am = context.getSystemService(AudioManager::class.java)
 @Volatile private var record: AudioRecord? = null
 @Volatile private var track: AudioTrack? = null
 @Volatile private var running = false
 private var capture: Thread? = null
 private var player: Thread? = null
 private val queue = LinkedBlockingQueue<ByteArray>()
 private var aec: AcousticEchoCanceler? = null
 private var ns: NoiseSuppressor? = null
 private var oldMode = AudioManager.MODE_NORMAL
 @Volatile private var lastPlayAt = 0L

 /** هل يعمل كاتم صدى حقيقي؟ إن لم يكن، يُخفض الميكروفون أثناء كلامه إلا إن ارتفع صوتك بوضوح. */
 val echoCancelled get() = aec?.enabled == true

 /** هل يتكلم الآن؟ */
 val playing get() = queue.isNotEmpty() || System.currentTimeMillis() - lastPlayAt < 250

 @SuppressLint("MissingPermission")
 fun start(inRate: Int, outRate: Int = 24_000, onChunk: (ByteArray) -> Unit, onLevel: (Float) -> Unit) {
  if (running) return
  running = true
  route(true)
  val min = AudioRecord.getMinBufferSize(inRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
  val rec = AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, inRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min * 2, inRate))
  if (rec.state != AudioRecord.STATE_INITIALIZED) { rec.release(); running = false; route(false); error("microphone unavailable") }
  record = rec
  if (AcousticEchoCanceler.isAvailable()) aec = runCatching { AcousticEchoCanceler.create(rec.audioSessionId)?.apply { enabled = true } }.getOrNull()
  if (NoiseSuppressor.isAvailable()) ns = runCatching { NoiseSuppressor.create(rec.audioSessionId)?.apply { enabled = true } }.getOrNull()
  val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
  val outMin = AudioTrack.getMinBufferSize(outRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
  track = AudioTrack.Builder().setAudioAttributes(attrs)
   .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(outRate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
   .setTransferMode(AudioTrack.MODE_STREAM).setBufferSizeInBytes(maxOf(outMin * 2, outRate / 5 * 2)).setSessionId(rec.audioSessionId).build()
   .also { it.play() }
  // 40 م.ث لكل قطعة: تأخير قليل دون إغراق الشبكة
  val frame = inRate / 25
  capture = Thread({
   rec.startRecording()
   val buf = ShortArray(frame)
   val bytes = ByteArray(frame * 2)
   while (running) {
    val n = rec.read(buf, 0, frame)
    if (n <= 0) continue
    var sum = 0.0
    for (i in 0 until n) { val v = buf[i] / 32768.0; sum += v * v }
    val level = sqrt(sum / n).toFloat()
    onLevel(level)
    // بلا كاتم صدى: لا نرسل صوته هو إليه، إلا إن تكلمت بصوت واضح لتقاطعه
    val muted = !echoCancelled && playing && level < BARGE_IN
    for (i in 0 until n) { val v = if (muted) 0 else buf[i].toInt(); bytes[i * 2] = (v and 0xff).toByte(); bytes[i * 2 + 1] = (v shr 8 and 0xff).toByte() }
    onChunk(if (n == frame) bytes.copyOf() else bytes.copyOf(n * 2))
   }
  }, "live-mic").apply { priority = Thread.MAX_PRIORITY; start() }
  player = Thread({
   while (running) {
    val pcm = queue.poll(200, TimeUnit.MILLISECONDS) ?: continue
    val t = track ?: break
    var off = 0
    while (off < pcm.size && running) { val w = t.write(pcm, off, pcm.size - off); if (w <= 0) break; off += w }
    lastPlayAt = System.currentTimeMillis()
   }
  }, "live-player").apply { start() }
 }

 /** قطعة من صوت الرد (PCM16 صغير-الطرف). */
 fun play(pcm: ByteArray) { if (running) { queue.offer(pcm); lastPlayAt = System.currentTimeMillis() } }

 /** قاطعته: يسكت فوراً ويرمي ما تبقى من الرد. */
 fun interrupt() {
  queue.clear()
  track?.let { runCatching { it.pause(); it.flush(); it.play() } }
  lastPlayAt = 0
 }

 fun stop() {
  if (!running) return
  running = false
  queue.clear()
  capture?.join(500); player?.join(500)
  record?.let { runCatching { it.stop() }; it.release() }; record = null
  track?.let { runCatching { it.stop() }; it.release() }; track = null
  aec?.release(); aec = null; ns?.release(); ns = null
  route(false)
 }

 /** مسار المكالمة يفعّل كاتم الصدى؛ والصوت يخرج من السماعة الخارجية إلا إن كانت سماعة رأس موصولة. */
 private fun route(on: Boolean) {
  val m = am ?: return
  runCatching {
   if (on) {
    oldMode = m.mode
    m.mode = AudioManager.MODE_IN_COMMUNICATION
    if (Build.VERSION.SDK_INT >= 31) {
     val devices = m.availableCommunicationDevices
     val headset = devices.firstOrNull { it.type in HEADSETS }
     (headset ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER })?.let { m.setCommunicationDevice(it) }
    } else {
     val wired = m.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { it.type in HEADSETS }
     @Suppress("DEPRECATION") run { m.isSpeakerphoneOn = !wired }
    }
   } else {
    if (Build.VERSION.SDK_INT >= 31) m.clearCommunicationDevice() else @Suppress("DEPRECATION") run { m.isSpeakerphoneOn = false }
    m.mode = oldMode
   }
  }
 }

 private companion object {
  const val BARGE_IN = 0.08f
  val HEADSETS = setOf(AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
   AudioDeviceInfo.TYPE_USB_HEADSET, 26 /* TYPE_BLE_HEADSET */)
 }
}
