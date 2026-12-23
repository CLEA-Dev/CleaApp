package com.drcmind.cleaapp

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.drcmind.cleaapp.ui.navigation.AppNavigation
import com.drcmind.cleaapp.ui.navigation.CalendarDeepLink
import com.drcmind.cleaapp.ui.theme.CleaAppTheme
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    private val calendarDeepLinkMonth = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        calendarDeepLinkMonth.value = CalendarDeepLink.parseMonth(intent?.data)
        setContent {
            CleaAppTheme {
                AppNavigation(
                    calendarDeepLinkMonth = calendarDeepLinkMonth,
                    onCalendarDeepLinkConsumed = { calendarDeepLinkMonth.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        CalendarDeepLink.parseMonth(intent.data)?.let { calendarDeepLinkMonth.value = it }
    }
}
