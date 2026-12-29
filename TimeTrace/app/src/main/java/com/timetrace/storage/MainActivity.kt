package com.timetrace.storage

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.timetrace.storage.ui.AppRoot
import com.timetrace.storage.ui.StorageViewModel
import com.timetrace.storage.ui.theme.TimeTraceTheme

class MainActivity : ComponentActivity() {

    private val vm: StorageViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TimeTraceTheme {
                AppRoot(vm)
            }
        }
    }
}
