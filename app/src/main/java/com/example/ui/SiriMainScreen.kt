package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.VolumeMute
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.*
import com.example.viewmodel.SiriViewModel
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.cos
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SiriMainScreen(
    viewModel: SiriViewModel = viewModel()
) {
    val context = LocalContext.current
    val lazyListState = rememberLazyListState()

    // State bindings
    val chatMessages by viewModel.chatHistory.collectAsStateWithLifecycle()
    val isListening by viewModel.isListening.collectAsStateWithLifecycle()
    val isAnalyzing by viewModel.isAnalyzing.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
    val orbPower by viewModel.orbPower.collectAsStateWithLifecycle()
    val speakToggled by viewModel.speakToggled.collectAsStateWithLifecycle()
    val statusText by viewModel.statusText.collectAsStateWithLifecycle()
    val partialInput by viewModel.partialSpeechInput.collectAsStateWithLifecycle()

    val notes by viewModel.notes.collectAsStateWithLifecycle()
    val reminders by viewModel.reminders.collectAsStateWithLifecycle()
    val alarms by viewModel.alarms.collectAsStateWithLifecycle()
    val wakeWordEnabled by viewModel.wakeWordEnabled.collectAsStateWithLifecycle()

    var textInputState by remember { mutableStateOf("") }
    var showKeyboardInput by remember { mutableStateOf(false) }
    var micPermissionGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    // Permission launcher
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        micPermissionGranted = granted
        if (granted) {
            viewModel.startVoiceListening()
        }
    }

    // Scroll chat to end when new messages arrive
    LaunchedEffect(chatMessages.size) {
        if (chatMessages.isNotEmpty()) {
            lazyListState.animateScrollToItem(chatMessages.size - 1)
        }
    }

    // Quick interaction triggers
    val onSuggestionClicked: (String) -> Unit = { suggestion ->
        textInputState = ""
        viewModel.processTextQuery(suggestion)
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent
    ) { innerPadding ->
        // Elegant Dark deep neutral slate background
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0F1113))
                .padding(innerPadding)
        ) {
            // Ambient glowing star/dots overlay mimicking cosmic sphere
            CosmicSpaceAmbientBack()

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
            ) {
                // Top Header / Dashboard
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "AXON AI",
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.SansSerif,
                            color = Color(0xFFE2E2E6),
                            modifier = Modifier.testTag("siri_title_header")
                        )
                        Text(
                            text = "ACTIVE INTELLIGENCE",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFD0BCFF),
                            letterSpacing = 1.5.sp
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Hands-free continuous wake word trigger ("Hey Axon")
                        IconButton(
                            onClick = { 
                                if (!micPermissionGranted) {
                                    permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                } else {
                                    viewModel.toggleWakeWord(!wakeWordEnabled)
                                }
                            },
                            modifier = Modifier
                                .background(
                                    if (wakeWordEnabled) Color(0x40D0BCFF) else Color(0xFF2D2F31),
                                    CircleShape
                                )
                                .border(
                                    1.dp,
                                    if (wakeWordEnabled) Color(0xFFD0BCFF) else Color(0xFF444746),
                                    CircleShape
                                )
                        ) {
                            Icon(
                                imageVector = if (wakeWordEnabled) Icons.Default.Mic else Icons.Default.MicOff,
                                contentDescription = "Toggle continuous wake word",
                                tint = if (wakeWordEnabled) Color(0xFFD0BCFF) else Color(0x8AFFFFFF),
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // Sound playback toggle
                        IconButton(
                            onClick = { viewModel.toggleSpeechMute() },
                            modifier = Modifier
                                .background(Color(0xFF2D2F31), CircleShape)
                                .border(1.dp, Color(0xFF444746), CircleShape)
                        ) {
                            Icon(
                                imageVector = if (speakToggled) Icons.Outlined.VolumeUp else Icons.Outlined.VolumeMute,
                                contentDescription = "Toggle speech",
                                tint = if (speakToggled) Color(0xFFD0BCFF) else Color(0x8AFFFFFF)
                            )
                        }

                        // Reset logs/history trash button
                        IconButton(
                            onClick = { viewModel.clearChatHistory() },
                            modifier = Modifier
                                .background(Color(0xFF2D2F31), CircleShape)
                                .border(1.dp, Color(0xFF444746), CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteSweep,
                                contentDescription = "Clear conversations",
                                tint = Color(0xFFC4C7C5)
                            )
                        }
                    }
                }

                // Chat logs & reactive cards block
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    LazyColumn(
                        state = lazyListState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        items(chatMessages) { message ->
                            SiriConversationItem(
                                message = message,
                                viewModel = viewModel,
                                onSuggestionClick = onSuggestionClicked
                            )
                        }
                    }

                    // Empty / Suggestion tips overlay showing siri power
                    if (chatMessages.size <= 1) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Hi there,",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xFF919194),
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "“Remind me to call Sarah at 5 PM tomorrow”",
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Light,
                                color = Color(0xFFE2E2E6),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(bottom = 24.dp)
                            )
                        }
                    }
                }

                // Temporary Partial Speech Text Preview
                AnimatedVisibility(
                    visible = partialInput.isNotEmpty() || isAnalyzing,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                            .background(Color(0xFF1D1B20), RoundedCornerShape(12.dp))
                            .border(1.dp, Color(0xFF49454F), RoundedCornerShape(12.dp))
                            .padding(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                size = 16.dp,
                                color = Color(0xFFD0BCFF),
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (partialInput.isNotEmpty()) partialInput else "Processing command...",
                                color = Color(0xFFE2E2E6),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                // Suggestion chips bottom row
                HorizontalSuggestionChips(onSuggestionClick = onSuggestionClicked)

                // Bottom vocal sphere / visualizer block
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp, top = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        // Dynamic Siri Orb Visualizer Canvas
                        SiriOrbVisualizer(
                            power = orbPower,
                            isListening = isListening,
                            isSpeaking = isSpeaking,
                            modifier = Modifier
                                .size(110.dp)
                                .clickable {
                                    if (isListening) {
                                        viewModel.stopVoiceListening()
                                    } else {
                                        if (micPermissionGranted) {
                                            viewModel.startVoiceListening()
                                        } else {
                                            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    }
                                }
                                .testTag("siri_orb_trigger")
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        // Status Info
                        Text(
                            text = statusText,
                            color = if (isListening) Color(0xFFD0BCFF) else Color(0xFF919194),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        // Keyboard Input Toggle to guarantee emulator usability
                        AnimatedVisibility(visible = showKeyboardInput) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0xFF2D2F31), RoundedCornerShape(24.dp))
                                    .border(1.dp, Color(0xFF444746), RoundedCornerShape(24.dp))
                                    .padding(horizontal = 12.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextField(
                                    value = textInputState,
                                    onValueChange = { textInputState = it },
                                    placeholder = { Text("Type your request...", color = Color(0xFF919194)) },
                                    colors = TextFieldDefaults.colors(
                                        focusedContainerColor = Color.Transparent,
                                        unfocusedContainerColor = Color.Transparent,
                                        disabledContainerColor = Color.Transparent,
                                        focusedIndicatorColor = Color.Transparent,
                                        unfocusedIndicatorColor = Color.Transparent,
                                        focusedTextColor = Color(0xFFE2E2E6),
                                        unfocusedTextColor = Color(0xFFE2E2E6)
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("siri_text_input"),
                                    keyboardOptions = KeyboardOptions(
                                        capitalization = KeyboardCapitalization.Sentences,
                                        imeAction = ImeAction.Send
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onSend = {
                                            if (textInputState.isNotBlank()) {
                                                viewModel.processTextQuery(textInputState)
                                                textInputState = ""
                                                showKeyboardInput = false
                                            }
                                        }
                                    ),
                                    maxLines = 1,
                                    singleLine = true
                                )

                                IconButton(
                                    onClick = {
                                        if (textInputState.isNotBlank()) {
                                            viewModel.processTextQuery(textInputState)
                                            textInputState = ""
                                            showKeyboardInput = false
                                        }
                                    },
                                    enabled = textInputState.isNotBlank()
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Send,
                                        contentDescription = "Send text",
                                        tint = if (textInputState.isNotBlank()) Color(0xFFD0BCFF) else Color(0x33FFFFFF)
                                    )
                                }
                            }
                        }

                        if (!showKeyboardInput) {
                            TextButton(
                                onClick = { showKeyboardInput = true },
                                colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFD0BCFF))
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Keyboard, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Type instead", fontSize = 12.sp)
                                }
                            }
                        } else {
                            TextButton(
                                onClick = { showKeyboardInput = false },
                                colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFF919194))
                            ) {
                                Text("Hide keyboard mode", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

// Custom ambient cosmic stardust layout background
@Composable
fun CosmicSpaceAmbientBack() {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val width = size.width
        val height = size.height
        val rand = java.util.Random(42L)

        // Draw 60 small cosmic stars
        repeat(60) {
            val cx = rand.nextFloat() * width
            val cy = rand.nextFloat() * height
            val r = 1.dp.toPx() + rand.nextFloat() * 1.5.dp.toPx()
            val alpha = 0.2f + rand.nextFloat() * 0.6f
            drawCircle(
                color = Color.White,
                radius = r,
                center = Offset(cx, cy),
                alpha = alpha
            )
        }

        // Ambient indigo-500/10, purple-500/20, and cyan-400/15 soft blur glows
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x1B6366F1), Color.Transparent), // indigo-500/10
                center = Offset(width * 0.5f, height * 0.45f),
                radius = width * 0.85f
            ),
            radius = width * 0.85f,
            center = Offset(width * 0.5f, height * 0.45f)
        )

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x33A855F7), Color.Transparent), // purple-500/20
                center = Offset(width * 0.5f, height * 0.55f),
                radius = width * 0.7f
            ),
            radius = width * 0.7f,
            center = Offset(width * 0.5f, height * 0.55f)
        )

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x2622D3EE), Color.Transparent), // cyan-400/15
                center = Offset(width * 0.5f, height * 0.65f),
                radius = width * 0.5f
            ),
            radius = width * 0.5f,
            center = Offset(width * 0.5f, height * 0.65f)
        )
    }
}

// Circular progress indicator sizes helper
@Composable
fun CircularProgressIndicator(
    size: Dp,
    color: Color,
    strokeWidth: Dp
) {
    Box(modifier = Modifier.size(size)) {
        CircularProgressIndicator(
            color = color,
            strokeWidth = strokeWidth,
            modifier = Modifier.fillMaxSize()
        )
    }
}

// Icon helper
@Composable
fun Icon(
    imageVector: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String?,
    size: Dp
) {
    Icon(
        imageVector = imageVector,
        contentDescription = contentDescription,
        modifier = Modifier.size(size)
    )
}

// Siri Dynamic Orb Canvas Visualizer
@Composable
fun SiriOrbVisualizer(
    power: Float, // From 0.0 to 1.0 representing microphone or voice intensity
    isListening: Boolean,
    isSpeaking: Boolean,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "SiriOrbOuter")
    
    // Rotating Phase Animations for liquid dynamics
    val angle1 by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "AngleOne"
    )

    val angle2 by infiniteTransition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(8000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "AngleTwo"
    )

    // Breathing pulse scale when resting
    val ambientBreathScale by infiniteTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(3500, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "Breath"
    )

    // Target scale based on voice/listening state
    val scaleFactor = animateFloatAsState(
        targetValue = when {
            isListening -> 1f + power * 0.4f
            isSpeaking -> 1f + power * 0.3f
            else -> ambientBreathScale
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "ScaleFactor"
    )

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseRadius = (size.width / 2.2f) * scaleFactor.value

            // 1. Draw concentric background soft visual glow aura
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0x3B6366F1), // indigo-500/20
                        Color(0x1FA855F7), // purple-500/10
                        Color.Transparent
                    ),
                    center = center,
                    radius = baseRadius * 1.5f
                ),
                radius = baseRadius * 1.5f,
                center = center
            )

            // Layered blended circle drawing
            // Draw Indigo-Purple Layer
            drawLiquidWaveCircle(
                center = center,
                radius = baseRadius * 0.95f,
                angleDegree = angle1,
                startColor = Color(0xBB6366F1),
                endColor = Color(0xBBA855F7),
                alpha = 0.7f
            )

            // Draw Warm Lavender-Pink Layer
            drawLiquidWaveCircle(
                center = center,
                radius = baseRadius * 0.88f,
                angleDegree = angle2 + 120f,
                startColor = Color(0xBBD0BCFF),
                endColor = Color(0xBBFF007A),
                alpha = 0.65f
            )

            // Draw Soft Turquoise Layer
            drawLiquidWaveCircle(
                center = center,
                radius = baseRadius * 0.82f,
                angleDegree = angle1 + 240f,
                startColor = Color(0xBB22D3EE), // cyan-400
                endColor = Color(0xBB6366F1),
                alpha = 0.6f
            )

            // Draw Central Shimmering White Core
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xE6FFFFFF),
                        Color(0x2BFFFFFF),
                        Color.Transparent
                    ),
                    center = center,
                    radius = baseRadius * 0.45f
                ),
                radius = baseRadius * 0.45f,
                center = center,
                blendMode = BlendMode.Screen
            )
        }

        // Center mic or speaker aesthetic icon overlay
        Box(
            modifier = Modifier
                .size(46.dp)
                .background(Color(0xFF2D2F31), CircleShape)
                .border(0.5.dp, Color(0xFF444746), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isListening) Icons.Filled.MicNone else Icons.Outlined.Mic,
                contentDescription = null,
                tint = if (isListening) Color(0xFFD0BCFF) else Color.White,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

// Math equations helper to offset wave centers elegantly
fun DrawScope.drawLiquidWaveCircle(
    center: Offset,
    radius: Float,
    angleDegree: Float,
    startColor: Color,
    endColor: Color,
    alpha: Float
) {
    val angleRad = Math.toRadians(angleDegree.toDouble())
    // Offset centers slightly to create a moving bubble boundary
    val dx = sin(angleRad).toFloat() * (radius * 0.08f)
    val dy = cos(angleRad).toFloat() * (radius * 0.08f)
    val shiftedCenter = Offset(center.x + dx, center.y + dy)

    drawCircle(
        brush = Brush.linearGradient(
            colors = listOf(startColor, endColor),
            start = Offset(shiftedCenter.x - radius, shiftedCenter.y - radius),
            end = Offset(shiftedCenter.x + radius, shiftedCenter.y + radius)
        ),
        radius = radius,
        center = shiftedCenter,
        alpha = alpha,
        blendMode = BlendMode.Screen
    )
}

// Conversation list item dispatcher
@Composable
fun SiriConversationItem(
    message: SiriMessage,
    viewModel: SiriViewModel,
    onSuggestionClick: (String) -> Unit
) {
    val isUser = message.role == "user"

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        if (!isUser) {
            // Little Siri Avatar icon indicator as per Elegant Dark styling
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .background(
                        Brush.radialGradient(
                            listOf(Color(0xFFD0BCFF), Color(0xFF381E72))
                        ),
                        CircleShape
                    )
                    .padding(4.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Assistant,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
        }

        Column(
            horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
            modifier = Modifier.weight(1f, fill = false)
        ) {
            // Main Text bubble and colors
            Box(
                modifier = Modifier
                    .background(
                        color = if (isUser) Color(0xFF381E72) else Color(0xFF2D2F31),
                        shape = RoundedCornerShape(
                            topStart = 16.dp,
                            topEnd = 16.dp,
                            bottomStart = if (isUser) 16.dp else 4.dp,
                            bottomEnd = if (isUser) 4.dp else 16.dp
                        )
                    )
                    .border(
                        1.dp,
                        if (isUser) Color(0xFF49454F) else Color(0xFF444746),
                        RoundedCornerShape(
                            topStart = 16.dp,
                            topEnd = 16.dp,
                            bottomStart = if (isUser) 16.dp else 4.dp,
                            bottomEnd = if (isUser) 4.dp else 16.dp
                        )
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(
                    text = message.text,
                    color = if (isUser) Color.White else Color(0xFFE2E2E6),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Normal,
                    fontFamily = FontFamily.SansSerif
                )
            }

            // Siri Action Widget Rendering Block
            if (!isUser && message.cardType != "general") {
                Spacer(modifier = Modifier.height(10.dp))
                ActionCardRouter(message, viewModel, onSuggestionClick)
            }
        }

        if (isUser) {
            Spacer(modifier = Modifier.width(8.dp))
            // User initials styled like profile badge
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .background(Color(0xFF2D2F31), CircleShape)
                    .border(1.dp, Color(0xFF444746), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "ME",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFD0BCFF)
                )
            }
        }
    }
}

// Router to inflate customized interactive card structures with modern style
@Composable
fun ActionCardRouter(
    message: SiriMessage,
    viewModel: SiriViewModel,
    onSuggestionClick: (String) -> Unit
) {
    val meta = message.cardMetadata ?: return

    when (message.cardType) {
        "alarm" -> {
            // Meta format: "rowId|hour|minute|label"
            val parts = meta.split("|")
            if (parts.size >= 4) {
                val id = parts[0].toLongOrNull() ?: 0L
                val hour = parts[1].toIntOrNull() ?: 8
                val minute = parts[2].toIntOrNull() ?: 12
                val label = parts[3]
                var alarmState by remember { mutableStateOf(true) }

                AlarmWidgetCard(
                    id = id,
                    hour = hour,
                    minute = minute,
                    label = label,
                    isEnabled = alarmState,
                    onToggle = { enabled ->
                        alarmState = enabled
                        viewModel.toggleAlarm(id, enabled)
                    },
                    onDelete = {
                        viewModel.deleteAlarm(id)
                    }
                )
            }
        }
        "note" -> {
            // Meta format: "rowId|noteTxt"
            val parts = meta.split("|")
            if (parts.size >= 2) {
                val id = parts[0].toLongOrNull() ?: 0L
                val content = parts[1]

                NoteWidgetCard(
                    id = id,
                    text = content,
                    onDelete = {
                        viewModel.deleteNote(id)
                    }
                )
            }
        }
        "reminder" -> {
            // Meta format: "rowId|title|isCom"
            val parts = meta.split("|")
            if (parts.size >= 3) {
                val id = parts[0].toLongOrNull() ?: 0L
                val title = parts[1]
                var isCompletedState by remember { mutableStateOf(parts[2].toBoolean()) }

                ReminderWidgetCard(
                    id = id,
                    title = title,
                    isCompleted = isCompletedState,
                    onToggle = { complete ->
                        isCompletedState = complete
                        viewModel.toggleReminder(id, complete)
                    },
                    onDelete = {
                        viewModel.deleteReminder(id)
                    }
                )
            }
        }
        "weather" -> {
            // Meta format: "city|tempCelsius|condition|icon"
            val parts = meta.split("|")
            if (parts.size >= 4) {
                val city = parts[0]
                val temp = parts[1].toIntOrNull() ?: 24
                val cond = parts[2]
                val icon = parts[3]

                WeatherWidgetCard(
                    city = city,
                    tempCelsius = temp,
                    condition = cond,
                    icon = icon
                )
            }
        }
        "call" -> {
            val parts = meta.split("|")
            if (parts.size >= 3) {
                val callName = parts[0]
                val phoneNumber = parts[1]
                val statusText = parts[2]

                CallWidgetCard(
                    contactName = callName,
                    phoneNumber = phoneNumber,
                    statusText = statusText,
                    onRedial = {
                        viewModel.executePhoneCallDirect(callName)
                    }
                )
            }
        }
        "api_key_error" -> {
            ApiKeyErrorWidgetCard()
        }
    }
}

// Horizontal Suggestions Scroll Block
@Composable
fun HorizontalSuggestionChips(
    onSuggestionClick: (String) -> Unit
) {
    val options = listOf(
        "📞 Call Henil",
        "⏰ Set alarm for 8 AM",
        "☀️ Weather in London",
        "📝 Write a reminder to walk the dog",
        "📔 Note: My grocery listing for tonight",
        "💡 Tell me a clever joke",
        "❓ Who created you?"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { opt ->
            Box(
                modifier = Modifier
                    .background(Color(0xFF2D2F31), RoundedCornerShape(20.dp))
                    .border(1.dp, Color(0xFF444746), RoundedCornerShape(20.dp))
                    .clickable { onSuggestionClick(opt) }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text(
                    text = opt,
                    color = Color(0xFFC4C7C5),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

// -------------------------------------------------------------
// Sleek Material 3 High-Fidelity Interactive Widget Components
// -------------------------------------------------------------

@Composable
fun AlarmWidgetCard(
    id: Long,
    hour: Int,
    minute: Int,
    label: String,
    isEnabled: Boolean,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    var exists by remember { mutableStateOf(true) }
    if (!exists) return

    Card(
        modifier = Modifier
            .width(280.dp)
            .padding(top = 4.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1D1B20)),
        border = BorderStroke(1.dp, Color(0xFF49454F)),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    color = Color.LightGray,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(4.dp))

                val formattedTime = String.format("%02d:%02d", hour, minute)
                Text(
                    text = formattedTime,
                    color = if (isEnabled) Color.White else Color.Gray,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(
                    checked = isEnabled,
                    onCheckedChange = { onToggle(it) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color(0xFFD0BCFF),
                        checkedTrackColor = Color(0x50D0BCFF)
                    )
                )

                Spacer(modifier = Modifier.width(6.dp))

                IconButton(onClick = {
                    exists = false
                    onDelete()
                }) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "Delete alarm",
                        tint = Color(0xFFFF5252)
                    )
                }
            }
        }
    }
}

@Composable
fun NoteWidgetCard(
    id: Long,
    text: String,
    onDelete: () -> Unit
) {
    var exists by remember { mutableStateOf(true) }
    if (!exists) return

    Card(
        modifier = Modifier
            .width(280.dp)
            .padding(top = 4.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1D1B20)),
        border = BorderStroke(1.dp, Color(0xFF49454F)),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = Color(0xFFD0BCFF),
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "NEW MEMO",
                        color = Color(0xFFD0BCFF),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                IconButton(
                    onClick = {
                        exists = false
                        onDelete()
                    },
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Delete note",
                        tint = Color.LightGray,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = text,
                color = Color.White,
                fontSize = 13.sp,
                lineHeight = 18.sp
            )
        }
    }
}

@Composable
fun ReminderWidgetCard(
    id: Long,
    title: String,
    isCompleted: Boolean,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    var exists by remember { mutableStateOf(true) }
    if (!exists) return

    Card(
        modifier = Modifier
            .width(280.dp)
            .padding(top = 4.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1D1B20)),
        border = BorderStroke(1.dp, Color(0xFF49454F)),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier
                .padding(12.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Checkbox(
                    checked = isCompleted,
                    onCheckedChange = { onToggle(it) },
                    colors = CheckboxDefaults.colors(
                        checkedColor = Color(0xFFD0BCFF),
                        checkmarkColor = Color(0xFF381E72)
                    )
                )

                Spacer(modifier = Modifier.width(6.dp))

                Text(
                    text = title,
                    color = if (isCompleted) Color.Gray else Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(end = 4.dp)
                )
            }

            IconButton(onClick = {
                exists = false
                onDelete()
            }) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Delete reminder",
                    tint = Color(0xFFFF5F5F)
                )
            }
        }
    }
}

@Composable
fun WeatherWidgetCard(
    city: String,
    tempCelsius: Int,
    condition: String,
    icon: String // "SUNNY", "RAINY", "CLOUDY", "SNOWY", "THUNDERSTORM"
) {
    // Weather styling based on weather type
    val themeGradient = when (icon) {
        "SUNNY" -> Brush.verticalGradient(listOf(Color(0xFF8F6300), Color(0xFF1E2606)))
        "RAINY" -> Brush.verticalGradient(listOf(Color(0xFF263353), Color(0xFF0F1420)))
        "CLOUDY" -> Brush.verticalGradient(listOf(Color(0xFF3B4858), Color(0xFF151B21)))
        "SNOWY" -> Brush.verticalGradient(listOf(Color(0xFF305B73), Color(0xFF0D171E)))
        "THUNDERSTORM" -> Brush.verticalGradient(listOf(Color(0xFF5B3073), Color(0xFF120320)))
        else -> Brush.verticalGradient(listOf(Color(0xFF1B243B), Color(0xFF0B0F19)))
    }

    val glowColor = when (icon) {
        "SUNNY" -> Color(0xFFF1CF6F)
        "RAINY" -> Color(0xFF6FB0F1)
        "CLOUDY" -> Color(0xFFBACAE0)
        "SNOWY" -> Color(0xFFD3FBFF)
        "THUNDERSTORM" -> Color(0xFFD687FF)
        else -> Color(0xFF8DA3D6)
    }

    Card(
        modifier = Modifier
            .width(280.dp)
            .padding(top = 4.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        border = BorderStroke(1.dp, glowColor.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(16.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(themeGradient)
                .padding(16.dp)
        ) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = city.uppercase(Locale.getDefault()),
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = condition,
                            color = Color(0xFFAEC4FF),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    val vectorIcon = when (icon) {
                        "SUNNY" -> Icons.Default.WbSunny
                        "RAINY" -> Icons.Default.WaterDrop
                        "CLOUDY" -> Icons.Default.Cloud
                        "SNOWY" -> Icons.Default.AcUnit
                        "THUNDERSTORM" -> Icons.Default.Thunderstorm
                        else -> Icons.Default.CloudQueue
                    }

                    Icon(
                        imageVector = vectorIcon,
                        contentDescription = "Weather condition",
                        tint = glowColor,
                        modifier = Modifier.size(36.dp)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "$tempCelsius°C",
                    fontSize = 42.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    fontFamily = FontFamily.SansSerif
                )
            }
        }
    }
}

@Composable
fun CallWidgetCard(
    contactName: String,
    phoneNumber: String,
    statusText: String,
    onRedial: () -> Unit
) {
    Card(
        modifier = Modifier
            .width(280.dp)
            .padding(top = 4.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1D1B20)),
        border = BorderStroke(1.dp, Color(0xFF00E676).copy(alpha = 0.5f)),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Outlined Green Phone badge
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(Color(0x1B00E676), CircleShape)
                        .border(1.dp, Color(0xFF00E676), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Call,
                        contentDescription = "Calling icon",
                        tint = Color(0xFF00E676),
                        modifier = Modifier.size(20.dp)
                    )
                }
                
                Spacer(modifier = Modifier.width(12.dp))
                
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = contactName,
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = phoneNumber,
                        color = Color.Gray,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(14.dp))
            
            HorizontalDivider(color = Color(0x1DFFFFFF), thickness = 1.dp)
            
            Spacer(modifier = Modifier.height(10.dp))
            
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Status Pill
                Box(
                    modifier = Modifier
                        .background(Color(0xFF263238), RoundedCornerShape(12.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = statusText.uppercase(Locale.ROOT),
                        color = Color(0xFF00E676),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                }
                
                // Redial action button (makes and ensures a minimum interactive touch target)
                TextButton(
                    onClick = onRedial,
                    colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFD0BCFF)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Call,
                        contentDescription = "Redial contact",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "REDIAL",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun ApiKeyErrorWidgetCard() {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp, horizontal = 4.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1D1B20)),
        border = BorderStroke(1.dp, Color(0xFFE91E63).copy(alpha = 0.5f)),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(Color(0x1BE91E63), CircleShape)
                        .border(1.dp, Color(0xFFE91E63), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.VpnKey,
                        contentDescription = "API key problem",
                        tint = Color(0xFFE91E63),
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Gemini API Connection Required",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "How to setup your AI Assistant Key",
                        color = Color.Gray,
                        fontSize = 12.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = Color(0x1DFFFFFF), thickness = 1.dp)
            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "To enable chat, weather diagnostics, alarm automation and smart actions, please configure your Gemini API key in AI Studio:",
                color = Color.LightGray,
                fontSize = 12.sp,
                lineHeight = 16.sp
            )

            Spacer(modifier = Modifier.height(12.dp))

            val stepsList = listOf(
                "Click the Secrets key icon 🔑 in the left-hand sidebar or menu of AI Studio.",
                "Add or update a secret named GEMINI_API_KEY.",
                "Paste your active Gemini API key and save changes.",
                "The web preview emulator will automatically reload and enable your assistant!"
            )

            stepsList.forEachIndexed { index, step ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(16.dp)
                            .background(Color(0xFFD0BCFF), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${index + 1}",
                            color = Color.Black,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = step,
                        color = Color.Gray,
                        fontSize = 11.sp,
                        lineHeight = 14.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0x0DFFFFFF), RoundedCornerShape(8.dp))
                    .padding(8.dp)
            ) {
                Text(
                    text = "💡 Offline direct calling triggers (like 'hey axon call henil') will continue to work hands-free even without an API key!",
                    color = Color(0xCCD0BCFF),
                    fontSize = 11.sp,
                    lineHeight = 14.sp
                )
            }
        }
    }
}

