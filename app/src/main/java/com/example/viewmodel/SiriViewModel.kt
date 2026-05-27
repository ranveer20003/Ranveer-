package com.example.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.*
import com.example.gemini.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

class SiriViewModel(application: Application) : AndroidViewModel(application) {

    private val TAG = "SiriViewModel"
    private val database = AppDatabase.getDatabase(application)
    private val repository = SiriRepository(database.siriDao())

    // Direct SharedPreferences settings cache
    private val sharedPrefs = application.getSharedPreferences("axon_prefs", android.content.Context.MODE_PRIVATE)

    private val _aiProvider = MutableStateFlow(sharedPrefs.getString("ai_provider", "GEMINI") ?: "GEMINI")
    val aiProvider: StateFlow<String> = _aiProvider.asStateFlow()

    private val _customGeminiKey = MutableStateFlow(
        sharedPrefs.getString("gemini_api_key", "").let { if (it.isNullOrBlank()) "AIzaSyBi7uojwG8cXUiKdReKUOuDGDzGEdZe-C4" else it }
    )
    val customGeminiKey: StateFlow<String> = _customGeminiKey.asStateFlow()

    private val _customGrokKey = MutableStateFlow(
        sharedPrefs.getString("grok_api_key", "").let { if (it.isNullOrBlank()) "AIzaSyBi7uojwG8cXUiKdReKUOuDGDzGEdZe-C4" else it }
    )
    val customGrokKey: StateFlow<String> = _customGrokKey.asStateFlow()

    fun updateSettings(provider: String, geminiKey: String, grokKey: String) {
        sharedPrefs.edit().apply {
            putString("ai_provider", provider)
            putString("gemini_api_key", geminiKey)
            putString("grok_api_key", grokKey)
            apply()
        }
        _aiProvider.value = provider
        _customGeminiKey.value = geminiKey
        _customGrokKey.value = grokKey
    }

    // Direct database state flows
    val chatHistory: StateFlow<List<SiriMessage>> = repository.chatHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val notes: StateFlow<List<SiriNote>> = repository.allNotes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val reminders: StateFlow<List<SiriReminder>> = repository.allReminders
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val alarms: StateFlow<List<SiriAlarm>> = repository.allAlarms
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Conversational & system UI states
    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isAnalyzing = MutableStateFlow(false)
    val isAnalyzing: StateFlow<Boolean> = _isAnalyzing.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _orbPower = MutableStateFlow(0f) // Normalized 0f to 1f representation of mic volume / speech wave
    val orbPower: StateFlow<Float> = _orbPower.asStateFlow()

    private val _speakToggled = MutableStateFlow(true) // Whether Siri speaks out loud
    val speakToggled: StateFlow<Boolean> = _speakToggled.asStateFlow()

    private val _statusText = MutableStateFlow("Tap Siri to talk")
    val statusText: StateFlow<String> = _statusText.asStateFlow()

    private val _partialSpeechInput = MutableStateFlow("")
    val partialSpeechInput: StateFlow<String> = _partialSpeechInput.asStateFlow()

    private val _weatherState = MutableStateFlow<WeatherCardData?>(null)
    val weatherState: StateFlow<WeatherCardData?> = _weatherState.asStateFlow()

    private val _wakeWordEnabled = MutableStateFlow(false)
    val wakeWordEnabled: StateFlow<Boolean> = _wakeWordEnabled.asStateFlow()

    fun toggleWakeWord(enabled: Boolean) {
        _wakeWordEnabled.value = enabled
        if (enabled) {
            startVoiceListening()
        } else {
            stopVoiceListening()
        }
    }

    // Engines
    private var textToSpeech: TextToSpeech? = null
    private var speechRecognizer: SpeechRecognizer? = null

    // Helper for countdown timer representation (Siri SiriShortcuts)
    data class WeatherCardData(
        val city: String,
        val tempCelsius: Int,
        val condition: String,
        val icon: String // "SUNNY", "RAINY", "CLOUDY", "SNOWY", "THUNDERSTORM"
    )

    init {
        initTextToSpeech()
        initSpeechRecognizer()
        insertInitialSiriGreetingIfNeeded()
    }

    private fun insertInitialSiriGreetingIfNeeded() {
        viewModelScope.launch {
            // Check if history is completely empty, and write a pleasant greeting
            val currentHistory = repository.chatHistory.first()
            if (currentHistory.isEmpty()) {
                val intro = SiriMessage(
                    role = "siri",
                    text = "Hello! I'm your Axon AI Assistant. Ask me to check the weather, set an alarm, write a reminder, save a note, or play a joke!",
                    cardType = "general"
                )
                repository.insertMessage(intro)
            }
        }
    }

    private fun initTextToSpeech() {
        textToSpeech = TextToSpeech(getApplication()) { status ->
            if (status == TextToSpeech.SUCCESS) {
                textToSpeech?.language = Locale.getDefault()
                textToSpeech?.setPitch(1.05f) // slightly higher, lively Siri voice
                textToSpeech?.setSpeechRate(1.05f) // natural fast speech

                textToSpeech?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _isSpeaking.value = true
                        simulateVoiceAmplitudePattern()
                    }

                    override fun onDone(utteranceId: String?) {
                        _isSpeaking.value = false
                        _orbPower.value = 0f
                        if (_wakeWordEnabled.value) {
                            viewModelScope.launch(Dispatchers.Main) {
                                kotlinx.coroutines.delay(400)
                                startVoiceListening()
                            }
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _isSpeaking.value = false
                        _orbPower.value = 0f
                        if (_wakeWordEnabled.value) {
                            viewModelScope.launch(Dispatchers.Main) {
                                kotlinx.coroutines.delay(400)
                                startVoiceListening()
                            }
                        }
                    }
                })
            } else {
                Log.e(TAG, "TTS Initialization failed!")
            }
        }
    }

    private fun initSpeechRecognizer() {
        viewModelScope.launch(Dispatchers.Main) {
            try {
                if (SpeechRecognizer.isRecognitionAvailable(getApplication())) {
                    speechRecognizer = SpeechRecognizer.createSpeechRecognizer(getApplication()).apply {
                        setRecognitionListener(object : RecognitionListener {
                            override fun onReadyForSpeech(params: Bundle?) {
                                _isListening.value = true
                                _statusText.value = "Listening..."
                                _partialSpeechInput.value = ""
                            }

                            override fun onBeginningOfSpeech() {}

                            override fun onRmsChanged(rmsdB: Float) {
                                // Normalize database level for the Siri Orb pulse (usually -2dB to 10dB)
                                val power = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                                _orbPower.value = power
                            }

                            override fun onBufferReceived(buffer: ByteArray?) {}

                            override fun onEndOfSpeech() {
                                _isListening.value = false
                                _orbPower.value = 0f
                                _statusText.value = "Processing..."
                            }

                            override fun onError(error: Int) {
                                _isListening.value = false
                                _orbPower.value = 0f
                                when (error) {
                                    SpeechRecognizer.ERROR_NO_MATCH -> {
                                        _statusText.value = if (_wakeWordEnabled.value) "Say 'Hey Axon'..." else "Sorry, I didn't catch that. Try again."
                                    }
                                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                                        _statusText.value = "Axon is busy. Speak again."
                                    }
                                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                                        _statusText.value = "Need Microphone Permission."
                                    }
                                    else -> {
                                        _statusText.value = "Press & request vocal query."
                                        Log.e(TAG, "SpeechRecognizer error: $error")
                                    }
                                }
                                if (_wakeWordEnabled.value) {
                                    viewModelScope.launch(Dispatchers.Main) {
                                        kotlinx.coroutines.delay(1000)
                                        startVoiceListening()
                                    }
                                }
                            }

                            override fun onResults(results: Bundle?) {
                                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                val text = matches?.firstOrNull()
                                if (!text.isNullOrBlank()) {
                                    val textNonNull = text!!
                                    if (_wakeWordEnabled.value) {
                                        val lowerText = textNonNull.lowercase(Locale.ROOT)
                                        val containsWake = lowerText.contains("hey axon") ||
                                                lowerText.contains("hey accent") ||
                                                lowerText.contains("exxon") ||
                                                lowerText.contains("axon") ||
                                                lowerText.contains("call henil")

                                        if (containsWake) {
                                            var cleanText = textNonNull
                                            val triggers = listOf("hey axon", "hey accent", "exxon", "axon")
                                            for (trigger in triggers) {
                                                val lowercaseClean = cleanText.lowercase(Locale.ROOT)
                                                if (lowercaseClean.startsWith(trigger)) {
                                                    cleanText = cleanText.substring(trigger.length).trim()
                                                    break
                                                }
                                            }

                                            if (cleanText.isBlank()) {
                                                speakAloud("Yes? I am listening.")
                                                _statusText.value = "Listening..."
                                                viewModelScope.launch(Dispatchers.Main) {
                                                    kotlinx.coroutines.delay(1000)
                                                    startVoiceListening()
                                                }
                                            } else {
                                                processTextQuery(cleanText)
                                            }
                                        } else {
                                            viewModelScope.launch(Dispatchers.Main) {
                                                kotlinx.coroutines.delay(800)
                                                startVoiceListening()
                                            }
                                        }
                                    } else {
                                        processTextQuery(textNonNull)
                                    }
                                } else {
                                    _statusText.value = if (_wakeWordEnabled.value) "Say 'Hey Axon'..." else "Tap Siri to talk"
                                    if (_wakeWordEnabled.value) {
                                        viewModelScope.launch(Dispatchers.Main) {
                                            kotlinx.coroutines.delay(1000)
                                            startVoiceListening()
                                        }
                                    }
                                }
                            }

                            override fun onPartialResults(partialResults: Bundle?) {
                                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                val text = matches?.firstOrNull()
                                if (!text.isNullOrBlank()) {
                                    _partialSpeechInput.value = text
                                }
                            }

                            override fun onEvent(eventType: Int, params: Bundle?) {}
                        })
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "SpeechRecognizer initialization failed", e)
            }
        }
    }

    // Toggle speech out loud
    fun toggleSpeechMute() {
        _speakToggled.value = !_speakToggled.value
        if (!_speakToggled.value && _isSpeaking.value) {
            textToSpeech?.stop()
            _isSpeaking.value = false
            _orbPower.value = 0f
        }
    }

    // Trigger Android speech input
    fun startVoiceListening() {
        if (_isSpeaking.value) {
            textToSpeech?.stop()
            _isSpeaking.value = false
            _orbPower.value = 0f
        }

        viewModelScope.launch(Dispatchers.Main) {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            }
            try {
                speechRecognizer?.startListening(intent)
            } catch (e: Exception) {
                _statusText.value = "Could not start mic: ${e.localizedMessage}"
            }
        }
    }

    fun stopVoiceListening() {
        viewModelScope.launch(Dispatchers.Main) {
            speechRecognizer?.stopListening()
            _isListening.value = false
        }
    }

    // Simulate Siri orb pulsating while Siri is speaking
    private fun simulateVoiceAmplitudePattern() {
        viewModelScope.launch {
            val random = Random()
            while (_isSpeaking.value) {
                // Fluctuates naturally to represent voice patterns
                _orbPower.value = 0.3f + random.nextFloat() * 0.5f
                kotlinx.coroutines.delay(100)
            }
            _orbPower.value = 0f
        }
    }

    // Process Siri query (Vocal or Typed)
    fun processTextQuery(userText: String) {
        if (userText.isBlank()) return

        // Instant offline call pre-check
        val lowerText = userText.lowercase(Locale.ROOT).trim()
        if (lowerText.startsWith("call ") || lowerText.contains("call henil") || (lowerText.contains("call ") && lowerText.contains("axon"))) {
            val contactName = extractContactName(userText)
            executePhoneCallDirect(contactName)
            return
        }

        _isAnalyzing.value = true
        _statusText.value = "Axon is thinking..."
        _partialSpeechInput.value = ""

        viewModelScope.launch(Dispatchers.IO) {
            // Save User Message to database
            val userMsg = SiriMessage(role = "user", text = userText)
            repository.insertMessage(userMsg)

            // Make Direct REST API call
            val responseText = queryGeminiModel(userText)
            _isAnalyzing.value = false

            if (responseText != null) {
                val siriActionObj = GeminiRetrofitClient.parseSiriResponse(responseText)
                if (siriActionObj != null) {
                    processSiriAction(siriActionObj)
                } else {
                    // Fallback to pure conversational response
                    val fallbackMsg = SiriMessage(role = "siri", text = responseText)
                    repository.insertMessage(fallbackMsg)
                    _statusText.value = "Tap Siri to talk"
                    speakAloud(responseText)
                }
            } else {
                val provider = _aiProvider.value
                val displayProvider = if (provider == "GROK") "xAI Grok" else "Google Gemini"
                _statusText.value = "$displayProvider is offline. Check API settings."
                val errorMsg = SiriMessage(
                    role = "siri",
                    text = "I'm having trouble connecting to $displayProvider. Please check your API Key in Settings or AI Studio secrets.",
                    cardType = "api_key_error",
                    cardMetadata = "show"
                )
                repository.insertMessage(errorMsg)
                speakAloud("I'm having trouble connecting to $displayProvider. Please verify your API key in Settings.")
            }
        }
    }

    // Query AI model (Gemini or Grok)
    private suspend fun queryGeminiModel(prompt: String): String? {
        val provider = _aiProvider.value
        var isGrok = provider == "GROK"

        var apiKey = if (isGrok) {
            _customGrokKey.value
        } else {
            val custom = _customGeminiKey.value
            if (custom.isNotBlank()) custom else BuildConfig.GEMINI_API_KEY
        }

        // Auto-detect Google API key supplied for Grok, or empty Grok key with a valid Gemini key
        if (isGrok && (apiKey.startsWith("AIzaSy") || apiKey.isBlank() || apiKey == "AIzaSyBi7uojwG8cXUiKdReKUOuDGDzGEdZe-C4")) {
            val geminiKey = if (_customGeminiKey.value.isNotBlank()) _customGeminiKey.value else BuildConfig.GEMINI_API_KEY
            if (geminiKey.startsWith("AIzaSy") && geminiKey != "MY_GEMINI_API_KEY") {
                isGrok = false
                apiKey = geminiKey
                Log.d(TAG, "Supplied key starts with AIzaSy. Routing via Gemini instead of Grok.")
            }
        }

        if (apiKey.isBlank() || apiKey == "MY_GEMINI_API_KEY") {
            Log.e(TAG, "API Key for $provider is empty or placeholder! Please configure it in Settings.")
            return null
        }

        // Fetch recent message history to provide short conversations
        val recentList = repository.chatHistory.first()

        // Construct dynamic system prompt with real dates & instructions
        val simpleDateFormat = SimpleDateFormat("EEEE, MMMM d, yyyy 'at' hh:mm a", Locale.getDefault())
        val dateString = simpleDateFormat.format(Date())

        val systemPrompt = """
            You are Axon, a highly intelligent, conversational, witty, and helpful Virtual Assistant running on Android.
            Keep your speech conversational, beautifully friendly, concise, and filled with clever remarks.
            The current date and time context is: $dateString.
            
            CRITICAL INFORMATION:
            - Ranveer is an engineer (Ranveer ek engineer hain). If anyone asks about Ranveer, proudly declare that Ranveer is an engineer with a friendly and supportive tone.
            
            You MUST ALWAYS respond in a RAW, SINGLE, strictly compliant JSON structure containing these fields:
            {
              "speech": "The narrative Axon spoken response containing words, greetings, or explanations with appropriate emoji. Keep it lively!",
              "action": "ONE_OF_THE_FOLLOWING: 'CREATE_ALARM', 'CREATE_NOTE', 'CREATE_REMINDER', 'CHECK_WEATHER', 'CLEAR_HISTORY', 'PLACE_CALL', 'NONE'",
              "alarm_hour": 7, // Optional (0 to 23)
              "alarm_minute": 0, // Optional (0 to 59)
              "alarm_label": "Axon alarm", // Optional
              "note_text": "Content of the note", // Optional
              "reminder_title": "Buy groceries", // Optional
              "weather_city": "Los Angeles", // Optional
              "call_name": "Name of contact to call (e.g. Henil)" // Optional
            }
            
            Always return JUST the raw JSON string. Do not wrap in markdown or prefix with ```json.
        """.trimIndent()

        if (isGrok) {
            val grokMessages = mutableListOf<GrokMessage>()
            grokMessages.add(GrokMessage(role = "system", content = systemPrompt))
            
            recentList.takeLast(10).forEach { msg ->
                val roleStr = if (msg.role == "siri") "assistant" else "user"
                grokMessages.add(GrokMessage(role = roleStr, content = msg.text))
            }
            grokMessages.add(GrokMessage(role = "user", content = prompt))

            val request = GrokChatRequest(
                messages = grokMessages,
                model = "grok-2-1212",
                responseFormat = GrokResponseFormat(type = "json_object"),
                temperature = 0.7f
            )

            return try {
                val bearerHeader = "Bearer $apiKey"
                val response = GeminiRetrofitClient.xaiService.createChatCompletion(bearerHeader, request)
                response.choices?.firstOrNull()?.message?.content
            } catch (e: Exception) {
                Log.e(TAG, "xAI Grok call failed", e)
                null
            }
        } else {
            val formattedHistory = recentList.takeLast(10).map { msg ->
                Content(parts = listOf(Part(text = "${msg.role.uppercase(Locale.ROOT)}: ${msg.text}")))
            }

            val sysInstructionContent = Content(parts = listOf(Part(text = systemPrompt)))
            val fullContents = formattedHistory + Content(parts = listOf(Part(text = prompt)))

            val request = GenerateContentRequest(
                contents = fullContents,
                generationConfig = GenerationConfig(
                    temperature = 0.7f,
                    responseMimeType = "application/json"
                ),
                systemInstruction = sysInstructionContent
            )

            return try {
                val response = GeminiRetrofitClient.service.generateContent(apiKey, request)
                response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
            } catch (e: Exception) {
                Log.e(TAG, "Gemini call failed", e)
                null
            }
        }
    }

    // Handle Siri Action parsed from Gemini JSON
    private suspend fun processSiriAction(actionResponse: GeminiRetrofitClient.SiriActionResponse) {
        val srvMsgText = actionResponse.speech
        var cardType = "general"
        var cardMeta: String? = null

        when (actionResponse.action) {
            "CREATE_ALARM" -> {
                val hour = actionResponse.alarmHour ?: 8
                val minute = actionResponse.alarmMinute ?: 0
                val label = actionResponse.alarmLabel ?: "Alarm"
                val newAlarm = SiriAlarm(hour = hour, minute = minute, label = label, isEnabled = true)
                val rowId = repository.insertAlarm(newAlarm)
                cardType = "alarm"
                cardMeta = "$rowId|$hour|$minute|$label"
            }
            "CREATE_NOTE" -> {
                val noteTxt = actionResponse.noteText
                if (!noteTxt.isNullOrBlank()) {
                    val newNote = SiriNote(text = noteTxt)
                    val rowId = repository.insertNote(newNote)
                    cardType = "note"
                    cardMeta = "$rowId|$noteTxt"
                }
            }
            "CREATE_REMINDER" -> {
                val remTitle = actionResponse.reminderTitle
                if (!remTitle.isNullOrBlank()) {
                    val newRem = SiriReminder(title = remTitle, isCompleted = false)
                    val rowId = repository.insertReminder(newRem)
                    cardType = "reminder"
                    cardMeta = "$rowId|$remTitle|false"
                }
            }
            "CHECK_WEATHER" -> {
                val city = actionResponse.weatherCity ?: "San Francisco"
                val (temp, desc, weatherType) = getRandomWeather(city)
                _weatherState.value = WeatherCardData(city, temp, desc, weatherType)
                cardType = "weather"
                cardMeta = "$city|$temp|$desc|$weatherType"
            }
            "PLACE_CALL" -> {
                val callName = actionResponse.callName ?: "Henil"
                val num = getPhoneNumberForName(callName)
                cardType = "call"
                cardMeta = "$callName|$num|DIALING"
                performDispatchCall(num)
            }
            "CLEAR_HISTORY" -> {
                repository.clearHistory()
                _isSpeaking.value = false
                textToSpeech?.stop()
                _orbPower.value = 0f
                _statusText.value = "History cleared"
                return
            }
        }

        // Insert Siri's response to DB
        val siriMsg = SiriMessage(
            role = "siri",
            text = srvMsgText,
            cardType = cardType,
            cardMetadata = cardMeta
        )
        repository.insertMessage(siriMsg)
        _statusText.value = "Tap Siri to talk"
        speakAloud(srvMsgText)
    }

    // Helper for simulating nice atmospheric weather
    private fun getRandomWeather(city: String): Triple<Int, String, String> {
        val random = Random()
        val temp = 12 + random.nextInt(23) // 12C to 35C
        val conditions = listOf(
            Pair("Sunny & Clear", "SUNNY"),
            Pair("Rainy & Wet", "RAINY"),
            Pair("Overcast & Cloudy", "CLOUDY"),
            Pair("Cool & Snowy", "SNOWY"),
            Pair("Slight Thunderstorm", "THUNDERSTORM")
        )
        val p = conditions[random.nextInt(conditions.size)]
        return Triple(temp, p.first, p.second)
    }

    // Speak Siri response aloud
    private fun speakAloud(text: String) {
        if (_speakToggled.value) {
            textToSpeech?.speak(
                text,
                TextToSpeech.QUEUE_FLUSH,
                null,
                "SiriUtterance_" + System.currentTimeMillis()
            )
        }
    }

    // Database manual utilities
    fun deleteNote(id: Long) {
        viewModelScope.launch { repository.deleteNoteById(id) }
    }

    fun toggleReminder(id: Long, completed: Boolean) {
        viewModelScope.launch { repository.updateReminderStatus(id, completed) }
    }

    fun deleteReminder(id: Long) {
        viewModelScope.launch { repository.deleteReminderById(id) }
    }

    fun toggleAlarm(id: Long, enabled: Boolean) {
        viewModelScope.launch { repository.updateAlarmStatus(id, enabled) }
    }

    fun deleteAlarm(id: Long) {
        viewModelScope.launch { repository.deleteAlarmById(id) }
    }

    fun clearChatHistory() {
        viewModelScope.launch {
            repository.clearHistory()
            insertInitialSiriGreetingIfNeeded()
        }
    }

    // --- Phone Calling Core Integration Support ---

    fun getPhoneNumberForName(name: String): String {
        val clean = name.lowercase(Locale.ROOT).trim()
        return when {
            clean.contains("henil") -> "+91 98765 43210"
            clean.contains("sarah") -> "+1 (555) 019-2834"
            clean.contains("papa") || clean.contains("dad") -> "+91 99999 88888"
            clean.contains("mom") || clean.contains("mum") -> "+91 88888 77777"
            else -> "+91 ${1000000000L + (Math.random() * 8999999999L).toLong()}"
        }
    }

    private fun extractContactName(text: String): String {
        val lower = text.lowercase(Locale.ROOT)
        var clean = text
        val wakeTriggers = listOf("hey axon", "hey accent", "exxon", "axon")
        for (trig in wakeTriggers) {
            if (clean.lowercase(Locale.ROOT).contains(trig)) {
                clean = clean.replace(trig, "", ignoreCase = true).trim()
            }
        }
        val callTriggers = listOf("call", "make a call to", "dial")
        for (trig in callTriggers) {
            val idx = clean.lowercase(Locale.ROOT).indexOf(trig)
            if (idx != -1) {
                clean = clean.substring(idx + trig.length).trim()
                break
            }
        }
        return clean.replace(Regex("[^a-zA-Z0-9 ]"), "").trim().capitalize(Locale.ROOT)
    }

    fun executePhoneCallDirect(contactName: String) {
        val name = if (contactName.isBlank()) "Henil" else contactName
        val num = getPhoneNumberForName(name)
        val speechResponse = "Calling $name now."
        
        viewModelScope.launch {
            val userMsg = SiriMessage(role = "user", text = "Call $name")
            repository.insertMessage(userMsg)
            
            val siriMsg = SiriMessage(
                role = "siri",
                text = speechResponse,
                cardType = "call",
                cardMetadata = "$name|$num|DIALING"
            )
            repository.insertMessage(siriMsg)
            _statusText.value = "Dialing $name..."
            speakAloud(speechResponse)
            
            // Dispatch Call Intent
            performDispatchCall(num)
        }
    }

    private fun performDispatchCall(phoneNumber: String) {
        val application = getApplication<Application>()
        val hasCallPermission = androidx.core.content.ContextCompat.checkSelfPermission(
            application,
            android.Manifest.permission.CALL_PHONE
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED

        val intent = if (hasCallPermission) {
            Intent(Intent.ACTION_CALL).apply {
                data = Uri.parse("tel:$phoneNumber")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent(Intent.ACTION_DIAL).apply {
                data = Uri.parse("tel:$phoneNumber")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        
        try {
            application.startActivity(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start call intent", e)
            try {
                val fallbackIntent = Intent(Intent.ACTION_DIAL).apply {
                    data = Uri.parse("tel:$phoneNumber")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                application.startActivity(fallbackIntent)
            } catch (ex: Exception) {
                Log.e(TAG, "Dialer fallback failed", ex)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        textToSpeech?.stop()
        textToSpeech?.shutdown()
        try {
            speechRecognizer?.destroy()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
