package com.example.screenshotcleaner

import android.Manifest
import android.app.Activity
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    ScreenshotCleanerApp()
                }
            }
        }
    }
}

@Composable
fun ScreenshotCleanerApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_IMAGES
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
        )
    }

    var screenshots by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var currentIndex by remember { mutableIntStateOf(0) }
    val trashQueue = remember { mutableStateListOf<Uri>() }
    val swipeHistory = remember { mutableStateListOf<Pair<Int, Boolean>>() } // index to wasDeleted

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        if (granted) {
            screenshots = loadScreenshots(context)
        }
    }

    val deleteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            Toast.makeText(context, "Deleted ${trashQueue.size} screenshots!", Toast.LENGTH_SHORT).show()
            trashQueue.clear()
            screenshots = loadScreenshots(context)
            currentIndex = 0
            swipeHistory.clear()
        }
    }

    LaunchedEffect(hasPermission) {
        if (hasPermission) {
            screenshots = loadScreenshots(context)
        } else {
            permissionLauncher.launch(permission)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Top Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Screenshots: ${screenshots.size - currentIndex} left",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Trash: ${trashQueue.size}",
                fontSize = 16.sp,
                color = Color(0xFFFF5252),
                fontWeight = FontWeight.Bold
            )
        }

        // Swipe Card Area
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            if (!hasPermission) {
                Button(onClick = { permissionLauncher.launch(permission) }) {
                    Text("Grant Gallery Permission")
                }
            } else if (screenshots.isEmpty()) {
                Text("No screenshots found!", fontSize = 18.sp)
            } else if (currentIndex >= screenshots.size) {
                Text("All caught up! Tap Delete below to clean up.", fontSize = 18.sp)
            } else {
                val currentUri = screenshots[currentIndex]
                val offsetX = remember(currentIndex) { Animatable(0f) }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                        .graphicsLayer {
                            rotationZ = offsetX.value / 40f
                        }
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xFF1E1E1E))
                        .pointerInput(currentIndex) {
                            detectDragGestures(
                                onDragEnd = {
                                    scope.launch {
                                        if (offsetX.value > 250f) {
                                            // Swiped Right -> Delete
                                            offsetX.animateTo(1200f, tween(200))
                                            trashQueue.add(currentUri)
                                            swipeHistory.add(currentIndex to true)
                                            currentIndex++
                                        } else if (offsetX.value < -250f) {
                                            // Swiped Left -> Keep
                                            offsetX.animateTo(-1200f, tween(200))
                                            swipeHistory.add(currentIndex to false)
                                            currentIndex++
                                        } else {
                                            // Snap back
                                            offsetX.animateTo(0f, tween(200))
                                        }
                                    }
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    scope.launch {
                                        offsetX.snapTo(offsetX.value + dragAmount.x)
                                    }
                                }
                            )
                        }
                ) {
                    AsyncImage(
                        model = currentUri,
                        contentDescription = "Screenshot",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit
                    )

                    // Visual Swipe Stamp
                    if (offsetX.value > 80f) {
                        Text(
                            text = "DELETE",
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 28.sp,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(24.dp)
                                .background(Color(0xFFD32F2F), RoundedCornerShape(8.dp))
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    } else if (offsetX.value < -80f) {
                        Text(
                            text = "KEEP",
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 28.sp,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(24.dp)
                                .background(Color(0xFF388E3C), RoundedCornerShape(8.dp))
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        // Bottom Controls
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "← Swipe Left to Keep   |   Swipe Right to Delete →",
                fontSize = 13.sp,
                color = Color.Gray,
                modifier = Modifier.padding(bottom = 12.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        if (swipeHistory.isNotEmpty()) {
                            val (prevIdx, wasDeleted) = swipeHistory.removeAt(swipeHistory.lastIndex)
                            if (wasDeleted && trashQueue.isNotEmpty()) {
