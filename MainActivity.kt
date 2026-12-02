package com.okumaarkadasim

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.text.Spannable
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class MainActivity : AppCompatActivity() {

    // ---- görünümler ----
    private lateinit var readPanel: View
    private lateinit var editPanel: View
    private lateinit var tvReader: TextView
    private lateinit var scroll: ScrollView
    private lateinit var etText: EditText
    private lateinit var btnPlay: MaterialButton
    private lateinit var btnMode: MaterialButton
    private lateinit var sbRate: SeekBar
    private lateinit var sbSize: SeekBar
    private lateinit var tvRate: TextView
    private lateinit var tvSize: TextView
    private lateinit var tvCount: TextView
    private lateinit var progress: ProgressBar

    // ---- metin durumu ----
    private var fullText: String = ""
    private var words: List<Word> = emptyList()
    private var sentences: List<Sentence> = emptyList()
    private var spannable: Spannable? = null
    private var curWord = -1

    // ---- okuma durumu ----
    private var playing = false
    private var mode = MODE_TTS
    private var gen = 0                     // eski geri çağrımları geçersiz kılar
    private var sawRange = false            // motor kelime konumu bildirdi mi
    private var rangeSupported = true

    // ---- konuşma ----
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var turkishOk = true
    private var curSentence = -1
    private var curOffset = 0

    private val main = Handler(Looper.getMainLooper())
    private var followRunnable: Runnable? = null

    // ---- vurgulama span'leri (tek nesne, yeri değişir) ----
    private val spanWord by lazy {
        android.text.style.BackgroundColorSpan(ContextCompat.getColor(this, R.color.hl_word))
    }
    private val spanSentence by lazy {
        android.text.style.BackgroundColorSpan(ContextCompat.getColor(this, R.color.hl_sentence))
    }
    private val spanDim by lazy {
        android.text.style.ForegroundColorSpan(ContextCompat.getColor(this, R.color.read_dim))
    }
    private val spanBold by lazy { android.text.style.StyleSpan(Typeface.BOLD) }

    // ---- dosya seçici ----
    private val pickFile =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) return@registerForActivityResult
            try {
                contentResolver.openInputStream(uri)?.use { ins ->
                    etText.setText(String(ins.readBytes(), Charsets.UTF_8))
                }
            } catch (e: Exception) {
                toast(getString(R.string.file_error))
            }
        }

    private var lastTouchX = 0f
    private var lastTouchY = 0f

    companion object {
        private const val MODE_TTS = 0
        private const val MODE_FOLLOW = 1
        private const val PREFS = "okuma_prefs"
        private const val KEY_TEXT = "text"
        private const val KEY_RATE = "rate"
        private const val KEY_SIZE = "size"
        private const val KEY_MODE = "mode"
    }

    // =====================================================================
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        readPanel = findViewById(R.id.readPanel)
        editPanel = findViewById(R.id.editPanel)
        tvReader = findViewById(R.id.tvReader)
        scroll = findViewById(R.id.scroll)
        etText = findViewById(R.id.etText)
        btnPlay = findViewById(R.id.btnPlay)
        btnMode = findViewById(R.id.btnMode)
        sbRate = findViewById(R.id.sbRate)
        sbSize = findViewById(R.id.sbSize)
        tvRate = findViewById(R.id.tvRate)
        tvSize = findViewById(R.id.tvSize)
        tvCount = findViewById(R.id.tvCount)
        progress = findViewById(R.id.progress)

        val prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        sbRate.progress = prefs.getInt(KEY_RATE, 35)
        sbSize.progress = prefs.getInt(KEY_SIZE, 6)
        mode = prefs.getInt(KEY_MODE, MODE_TTS)

        applyRateLabel()
        applySizeLabel()
        applyModeLabel()

        wireControls()
        initTts()

        // "Paylaş" ile gelen metin, yoksa en son okunan metin
        val shared = sharedText()
        val saved = prefs.getString(KEY_TEXT, null)
        when {
            !shared.isNullOrBlank() -> prepare(shared)
            !saved.isNullOrBlank() -> prepare(saved)
            else -> { /* boş ekran mesajı layout'tan gelir */ }
        }
    }

    private fun sharedText(): String? {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            return intent.getStringExtra(Intent.EXTRA_TEXT)
        }
        return null
    }

    // =====================================================================
    // KONTROLLER
    // =====================================================================
    private fun wireControls() {

        btnPlay.setOnClickListener {
            if (words.isEmpty()) { openEdit(); return@setOnClickListener }
            if (playing) stopReading() else startReading(if (curWord < 0) 0 else curWord)
        }

        findViewById<MaterialButton>(R.id.btnRestart).setOnClickListener {
            if (words.isEmpty()) return@setOnClickListener
            stopReading()
            clearHighlight()
            startReading(0)
        }

        findViewById<MaterialButton>(R.id.btnPrev).setOnClickListener {
            if (sentences.isEmpty()) return@setOnClickListener
            val cur = max(0, TextModel.sentenceOfWord(sentences, max(0, curWord)))
            // cümlenin ortasındaysak başa dön, başındaysak bir önceki cümleye
            val target = if (curWord > sentences[cur].wStart) cur else max(0, cur - 1)
            stopReading()
            startReading(sentences[target].wStart)
        }

        findViewById<MaterialButton>(R.id.btnNext).setOnClickListener {
            if (sentences.isEmpty()) return@setOnClickListener
            val cur = max(0, TextModel.sentenceOfWord(sentences, max(0, curWord)))
            val target = min(sentences.size - 1, cur + 1)
            stopReading()
            startReading(sentences[target].wStart)
        }

        btnMode.setOnClickListener {
            mode = if (mode == MODE_TTS) MODE_FOLLOW else MODE_TTS
            getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putInt(KEY_MODE, mode).apply()
            applyModeLabel()
            stopReading()
        }

        sbRate.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                applyRateLabel()
                tts?.setSpeechRate(rateValue())
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {
                getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putInt(KEY_RATE, sbRate.progress).apply()
                if (playing) {
                    val at = if (curWord < 0) 0 else curWord
                    stopReading()
                    startReading(at)
                }
            }
        })

        sbSize.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                applySizeLabel()
                tvReader.textSize = sizeValue().toFloat()
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {
                getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putInt(KEY_SIZE, sbSize.progress).apply()
            }
        })

        // kelimeye dokunma
        tvReader.isClickable = true
        tvReader.setOnTouchListener { _, ev ->
            if (ev.action == MotionEvent.ACTION_DOWN) {
                lastTouchX = ev.x
                lastTouchY = ev.y
            }
            false
        }
        tvReader.setOnClickListener {
            if (words.isEmpty()) { openEdit(); return@setOnClickListener }
            val layout = tvReader.layout ?: return@setOnClickListener
            val x = lastTouchX - tvReader.totalPaddingLeft
            val y = lastTouchY - tvReader.totalPaddingTop
            val line = layout.getLineForVertical(y.toInt())
            val off = layout.getOffsetForHorizontal(line, x)
            val idx = TextModel.wordIndexAtChar(words, off)
            if (idx >= 0) {
                stopReading()
                startReading(idx)
            }
        }

        // --- metin giriş ekranı ---
        findViewById<MaterialButton>(R.id.btnEdit).setOnClickListener { openEdit() }
        findViewById<MaterialButton>(R.id.btnCancel).setOnClickListener { closeEdit() }
        findViewById<MaterialButton>(R.id.btnSample).setOnClickListener {
            etText.setText(TextModel.SAMPLE)
        }
        findViewById<MaterialButton>(R.id.btnFile).setOnClickListener {
            pickFile.launch(arrayOf("text/plain"))
        }
        findViewById<MaterialButton>(R.id.btnPaste).setOnClickListener {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val clip = cm?.primaryClip
            if (clip == null || clip.itemCount == 0) {
                toast(getString(R.string.clipboard_empty))
            } else {
                val t = clip.getItemAt(0).coerceToText(this).toString()
                if (TextUtils.isEmpty(t.trim())) toast(getString(R.string.clipboard_empty))
                else etText.setText(t)
            }
        }
        findViewById<MaterialButton>(R.id.btnSave).setOnClickListener {
            val t = etText.text.toString()
            if (t.isBlank()) { etText.requestFocus(); return@setOnClickListener }
            closeEdit()
            prepare(t)
        }
    }

    private fun openEdit() {
        stopReading()
        etText.setText(fullText)
        editPanel.visibility = View.VISIBLE
        readPanel.visibility = View.GONE
    }

    private fun closeEdit() {
        hideKeyboard()
        editPanel.visibility = View.GONE
        readPanel.visibility = View.VISIBLE
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onBackPressed() {
        if (editPanel.visibility == View.VISIBLE) closeEdit()
        else super.onBackPressed()
    }

    private fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(etText.windowToken, 0)
    }

    private fun rateValue(): Float = (sbRate.progress + 50) / 100f
    private fun sizeValue(): Int = sbSize.progress + 20

    private fun applyRateLabel() {
        tvRate.text = String.format(Locale.forLanguageTag("tr"), "%.2f×", rateValue())
    }

    private fun applySizeLabel() {
        tvSize.text = "${sizeValue()} sp"
        tvReader.textSize = sizeValue().toFloat()
    }

    private fun applyModeLabel() {
        btnMode.text = getString(
            if (mode == MODE_TTS) R.string.mode_tts else R.string.mode_follow
        )
    }

    // =====================================================================
    // METİN HAZIRLAMA
    // =====================================================================
    private fun prepare(text: String) {
        stopReading()
        fullText = text.replace("\r\n", "\n").trim()
        words = TextModel.tokenize(fullText)
        sentences = TextModel.sentences(fullText, words)

        tvReader.setText(fullText, TextView.BufferType.SPANNABLE)
        spannable = tvReader.text as? Spannable
        tvReader.textSize = sizeValue().toFloat()

        curWord = -1
        curSentence = -1
        progress.progress = 0
        tvCount.text = "0 / ${words.size}"
        scroll.scrollTo(0, 0)

        getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_TEXT, fullText).apply()
    }

    private fun clearHighlight() {
        val sp = spannable ?: return
        sp.removeSpan(spanWord)
        sp.removeSpan(spanSentence)
        sp.removeSpan(spanDim)
        sp.removeSpan(spanBold)
        curWord = -1
        curSentence = -1
        progress.progress = 0
        tvCount.text = "0 / ${words.size}"
    }

    // =====================================================================
    // VURGULAMA
    // =====================================================================
    private fun highlight(i: Int) {
        if (i < 0 || i >= words.size || i == curWord) return
        curWord = i
        val sp = spannable ?: return
        val w = words[i]

        sp.removeSpan(spanSentence)
        sp.removeSpan(spanDim)
        sp.removeSpan(spanWord)
        sp.removeSpan(spanBold)

        val sIdx = TextModel.sentenceOfWord(sentences, i)
        if (sIdx >= 0) {
            val s = sentences[sIdx]
            sp.setSpan(
                spanSentence, words[s.wStart].start, words[s.wEnd].end,
                Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        if (w.start > 0) {
            sp.setSpan(spanDim, 0, w.start, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        sp.setSpan(spanWord, w.start, w.end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        sp.setSpan(spanBold, w.start, w.end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)

        if (words.isNotEmpty()) progress.progress = (i + 1) * 1000 / words.size
        tvCount.text = "${i + 1} / ${words.size}"
        scrollToWord(i)
    }

    private fun scrollToWord(i: Int) {
        val layout = tvReader.layout ?: return
        if (i < 0 || i >= words.size) return
        val off = words[i].start.coerceIn(0, max(0, tvReader.text.length - 1))
        val line = layout.getLineForOffset(off)
        val lineTop = layout.getLineTop(line) + tvReader.paddingTop
        val lineH = layout.getLineBottom(line) - layout.getLineTop(line)
        val target = max(0, lineTop - scroll.height / 2 + lineH / 2)
        if (abs(target - scroll.scrollY) > scroll.height / 5) {
            scroll.smoothScrollTo(0, target)
        }
    }

    // =====================================================================
    // OKUMAYI BAŞLAT / DURDUR
    // =====================================================================
    private fun startReading(index: Int) {
        if (words.isEmpty()) return
        gen++
        playing = true
        btnPlay.text = getString(R.string.pause)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        if (mode == MODE_TTS && ttsReady) {
            val sIdx = max(0, TextModel.sentenceOfWord(sentences, index))
            speakSentence(sIdx, index)
        } else {
            runFollow(index, words.size - 1, followWpm(), true)
        }
    }

    private fun stopReading() {
        gen++
        playing = false
        cancelFollow()
        main.removeCallbacksAndMessages(null)
        try { tts?.stop() } catch (e: Exception) { /* yok sayılır */ }
        btnPlay.text = getString(R.string.play)
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun endReading() {
        playing = false
        cancelFollow()
        btnPlay.text = getString(R.string.play)
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (words.isNotEmpty()) highlight(words.size - 1)
    }

    // =====================================================================
    // KONUŞMA
    // =====================================================================
    private fun initTts() {
        val holder = arrayOfNulls<TextToSpeech>(1)
        holder[0] = TextToSpeech(this) { status ->
            val engine = holder[0]
            main.post { onTtsInit(status, engine) }
        }
        tts = holder[0]
    }

    private fun onTtsInit(status: Int, engine: TextToSpeech?) {
        if (status != TextToSpeech.SUCCESS || engine == null) {
            ttsReady = false
            mode = MODE_FOLLOW
            applyModeLabel()
            AlertDialog.Builder(this)
                .setMessage(R.string.no_engine)
                .setPositiveButton(android.R.string.ok, null)
                .show()
            return
        }

        val result = engine.setLanguage(Locale.forLanguageTag("tr-TR"))
        turkishOk = result != TextToSpeech.LANG_MISSING_DATA &&
                result != TextToSpeech.LANG_NOT_SUPPORTED
        engine.setSpeechRate(rateValue())
        engine.setPitch(1.0f)
        engine.setOnUtteranceProgressListener(progressListener)
        ttsReady = true

        if (!turkishOk) {
            AlertDialog.Builder(this)
                .setMessage(R.string.no_turkish)
                .setPositiveButton(R.string.install_voice) { _, _ ->
                    try {
                        startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA))
                    } catch (e: Exception) {
                        toast(getString(R.string.file_error))
                    }
                }
                .setNegativeButton(R.string.later, null)
                .show()
        }
    }

    private val progressListener = object : UtteranceProgressListener() {

        override fun onStart(utteranceId: String?) { /* gerek yok */ }

        /** Android motorun okuduğu kelimenin tam konumunu buradan bildirir. */
        override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
            val id = utteranceId ?: return
            if (!idMatchesGen(id)) return
            sawRange = true
            rangeSupported = true
            val ci = curOffset + start
            main.post {
                if (!playing) return@post
                highlight(TextModel.wordIndexAtChar(words, ci))
            }
        }

        override fun onDone(utteranceId: String?) {
            val id = utteranceId ?: return
            if (!idMatchesGen(id)) return
            main.post {
                if (!playing) return@post
                val s = sentences.getOrNull(curSentence)
                if (s != null) highlight(s.wEnd)
                if (curSentence + 1 < sentences.size) {
                    speakSentence(curSentence + 1, -1)
                } else {
                    endReading()
                }
            }
        }

        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String?) {
            onError(utteranceId, -1)
        }

        override fun onError(utteranceId: String?, errorCode: Int) {
            val id = utteranceId ?: return
            if (!idMatchesGen(id)) return
            main.post {
                if (!playing) return@post
                if (curSentence + 1 < sentences.size) speakSentence(curSentence + 1, -1)
                else endReading()
            }
        }
    }

    private fun idMatchesGen(id: String): Boolean {
        val g = id.substringAfter("g", "").substringBefore("-")
        return g.toIntOrNull() == gen
    }

    private fun speakSentence(sIdx: Int, fromWord: Int) {
        val engine = tts
        if (engine == null || sIdx < 0 || sIdx >= sentences.size) { endReading(); return }

        val s = sentences[sIdx]
        val startWord = if (fromWord > s.wStart) fromWord else s.wStart
        if (startWord >= words.size) { endReading(); return }

        curSentence = sIdx
        curOffset = words[startWord].start
        sawRange = false
        highlight(startWord)

        val end = min(s.cEnd, fullText.length)
        if (curOffset >= end) {
            if (sIdx + 1 < sentences.size) speakSentence(sIdx + 1, -1) else endReading()
            return
        }
        val chunk = fullText.substring(curOffset, end)
        if (chunk.isBlank()) {
            if (sIdx + 1 < sentences.size) speakSentence(sIdx + 1, -1) else endReading()
            return
        }

        val myGen = gen
        engine.speak(chunk, TextToSpeech.QUEUE_FLUSH, null, "g$myGen-s$sIdx")

        // Motor kelime konumu bildirmiyorsa vurgulamayı zamanlayıcıyla yürüt.
        if (!rangeSupported) {
            runFollow(startWord, s.wEnd, ttsWpm(), false)
        } else {
            main.postDelayed({
                if (playing && myGen == gen && !sawRange) {
                    rangeSupported = false
                    runFollow(startWord, s.wEnd, ttsWpm(), false)
                }
            }, 600)
        }
    }

    private fun ttsWpm(): Double = 150.0 * rateValue()
    private fun followWpm(): Double = 130.0 * rateValue()

    // =====================================================================
    // SESSİZ TAKİP (zamanlayıcı)
    // =====================================================================
    private fun runFollow(from: Int, to: Int, wpm: Double, finishAtEnd: Boolean) {
        cancelFollow()
        if (words.isEmpty()) return

        val base = 60000.0 / max(40.0, wpm)
        var i = from
        val myGen = gen

        val step = object : Runnable {
            override fun run() {
                if (!playing || myGen != gen) return
                if (i > to || i >= words.size) {
                    if (finishAtEnd) endReading()
                    return
                }
                highlight(i)

                val w = words[i].text
                val letters = w.count { it.isLetterOrDigit() }
                var d = base * (0.72 + min(letters, 14) / 9.0)

                val trimmed = w.trimEnd('"', '\'', '”', '’', '»', ')', ']')
                if (trimmed.isNotEmpty()) {
                    when (trimmed.last()) {
                        '.', '!', '?', '…', ':' -> d += base * 1.4
                        ',', ';' -> d += base * 0.6
                    }
                }
                i++
                main.postDelayed(this, d.toLong())
            }
        }
        followRunnable = step
        main.post(step)
    }

    private fun cancelFollow() {
        followRunnable?.let { main.removeCallbacks(it) }
        followRunnable = null
    }

    // =====================================================================
    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    override fun onPause() {
        super.onPause()
        if (playing) stopReading()
    }

    override fun onDestroy() {
        cancelFollow()
        main.removeCallbacksAndMessages(null)
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (e: Exception) { /* yok sayılır */ }
        tts = null
        super.onDestroy()
    }
}
