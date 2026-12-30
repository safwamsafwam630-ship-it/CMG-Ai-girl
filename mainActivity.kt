package com.cmg.aigirl

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var tts: TextToSpeech
    private lateinit var outputText: TextView
    private lateinit var moodSpinner: Spinner
    private lateinit var moodAdapter: ArrayAdapter<String>

    private var hasPermission = false
    private val prefsName = "cmg_ai_girl_prefs"
    private val aiEndpoint = "" // Optional: add your backend URL for real Chat/Image/Video API

    private val moods = linkedMapOf(
        "Normal" to "Calm, clear, helpful tone.",
        "Girlfriend" to "Affectionate, caring, playful tone.",
        "Angry Girlfriend" to "Dramatic, teasing tone, still answers.",
        "Good Girlfriend" to "Sweet, supportive, respectful tone.",
        "Teacher" to "Step-by-step teaching tone.",
        "Islamic Teacher" to "Gentle, respectful, ethical guidance.",
        "Friendly" to "Warm, casual, upbeat tone.",
        "Hungry" to "Playfully mentions food while helping.",
        "Good Friend" to "Loyal, grounded tone.",
        "Best Friend" to "Candid, hype tone."
    )

    private val memoryList = mutableListOf<String>()

    private val voiceLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        val spoken = res.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull() ?: return@registerForActivityResult
        handleCommand(spoken)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        loadSavedMoods()
        loadMemory()

        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts.language = Locale("hi", "IN")
            }
        }

        val permSwitch = findViewById<Switch>(R.id.switchControlPerm)
        moodSpinner = findViewById(R.id.spinnerMood)
        val input = findViewById<EditText>(R.id.editCommand)
        val customName = findViewById<EditText?>(R.id.editCustomMoodName)
        val customRule = findViewById<EditText?>(R.id.editCustomMoodRule)
        val addMoodBtn = findViewById<Button?>(R.id.btnAddMood)
        val sendBtn = findViewById<Button>(R.id.btnSend)
        val micBtn = findViewById<Button>(R.id.btnMic)
        outputText = findViewById(R.id.txtOutput)

        moodAdapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            moods.keys.toMutableList()
        )
        moodSpinner.adapter = moodAdapter

        if (memoryList.isNotEmpty()) {
            outputText.text = memoryList.takeLast(8).joinToString("\n\n")
        }

        permSwitch.setOnCheckedChangeListener { _, isChecked ->
            hasPermission = isChecked
            speak(if (isChecked) "Ji Boss, control permission on hai." else "Permission off hai.")
        }

        addMoodBtn?.setOnClickListener {
            val name = customName?.text?.toString()?.trim().orEmpty()
            val rule = customRule?.text?.toString()?.trim().orEmpty()
            if (name.isNotEmpty() && rule.isNotEmpty()) {
                moods[name] = rule
                saveMoods()
                refreshMoodSpinner(name)
                customName?.text?.clear()
                customRule?.text?.clear()
                val msg = "Ji Boss, custom feeling '$name' save ho gayi."
                saveAndShow("AI", msg)
                speak(msg)
            }
        }

        sendBtn.setOnClickListener {
            val text = input.text.toString().trim()
            if (text.isNotEmpty()) {
                handleCommand(text)
                input.text.clear()
            }
        }

        micBtn.setOnClickListener {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
            }
            voiceLauncher.launch(intent)
        }
    }

    private fun handleCommand(rawText: String) {
        var text = rawText.trim()
        val lower = text.lowercase(Locale.ROOT)
        val mood = moodSpinner.selectedItem?.toString() ?: "Normal"
        val moodRule = moods[mood] ?: "Helpful tone."

        if (lower.contains("hey cmg ai girl") || lower.contains("cmg ai girl")) {
            text = text.replace(Regex("(?i)(hey\\s*)?cmg\\s*ai\\s*girl"), "").trim()
            if (text.isEmpty()) {
                val greet = "Haan Boss, CMG AI Girl ready hai."
                saveAndShow("AI", greet)
                speak(greet)
                return
            }
        }

        saveAndShow("Boss", text)

        val cleanLower = text.lowercase(Locale.ROOT)
        if (cleanLower.contains("instagram") || cleanLower.contains("insta")) {
            if (!hasPermission) {
                val deny = "Boss, pehle Phone Control Permission switch on karo."
                saveAndShow("AI", deny)
                speak(deny)
                return
            }
            val query = cleanLower.substringAfter("search", "").trim().ifEmpty { "Safwam1300" }
            openInstagram(query)
            val msg = "Ji Boss [$mood], Instagram khol diya — $query"
            saveAndShow("AI", msg)
            speak(msg)
            return
        }

        if (cleanLower.contains("image") || cleanLower.contains("photo") || cleanLower.contains("video")) {
            val mediaMsg = if (aiEndpoint.isBlank()) {
                "Ji Boss [$mood]: '$text' ke liye prompt tayyar hai. Backend endpoint jodne par real image/video banegi."
            } else {
                "Ji Boss [$mood]: Media request backend ($aiEndpoint) ko bheji gayi — $text"
            }
            saveAndShow("AI", mediaMsg)
            speak(mediaMsg)
            return
        }

        val reply = buildMoodReply(mood, moodRule, text)
        saveAndShow("AI", reply)
        speak(reply)
    }

    private fun buildMoodReply(mood: String, rule: String, text: String): String {
        val recentCount = memoryList.size
        return "Ji Boss [$mood | $rule | Mem:$recentCount]: CMG AI Girl ne yaad rakh liya — $text"
    }

    private fun saveAndShow(sender: String, msg: String) {
        val entry = "$sender: $msg"
        memoryList.add(entry)
        if (memoryList.size > 100) {
            memoryList.removeAt(0)
        }
        val arr = JSONArray()
        memoryList.forEach { arr.put(it) }
        getSharedPreferences(prefsName, Context.MODE_PRIVATE)
            .edit()
            .putString("memory_json", arr.toString())
            .apply()

        outputText.text = memoryList.takeLast(12).joinToString("\n\n")
    }

    private fun loadMemory() {
        val raw = getSharedPreferences(prefsName, Context.MODE_PRIVATE)
            .getString("memory_json", "[]") ?: "[]"
        val arr = JSONArray(raw)
        memoryList.clear()
        for (i in 0 until arr.length()) {
            memoryList.add(arr.optString(i))
        }
    }

    private fun saveMoods() {
        val obj = JSONObject()
        moods.forEach { (k, v) -> obj.put(k, v) }
        getSharedPreferences(prefsName, Context.MODE_PRIVATE)
            .edit()
            .putString("moods_json", obj.toString())
            .apply()
    }

    private fun loadSavedMoods() {
        val raw = getSharedPreferences(prefsName, Context.MODE_PRIVATE)
            .getString("moods_json", null) ?: return
        val obj = JSONObject(raw)
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            moods[k] = obj.optString(k, "Custom feeling tone.")
        }
    }

    private fun refreshMoodSpinner(selectName: String) {
        val list = moods.keys.toMutableList()
        moodAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, list)
        moodSpinner.adapter = moodAdapter
        val idx = list.indexOf(selectName)
        if (idx >= 0) moodSpinner.setSelection(idx)
    }

    private fun openInstagram(query: String) {
        val appIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.instagram.com/_u/$query/")).apply {
            setPackage("com.instagram.android")
        }
        try {
            startActivity(appIntent)
        } catch (_: Exception) {
            startActivity(
                Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.instagram.com/explore/search/keyword/?q=${Uri.encode(query)}")
                )
            )
        }
    }

    private fun speak(msg: String) {
        tts.speak(msg, TextToSpeech.QUEUE_FLUSH, null, "cmg_utt")
    }

    override fun onDestroy() {
        tts.shutdown()
        super.onDestroy()
    }
}
