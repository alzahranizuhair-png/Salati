package com.salati.app.ui.more

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.salati.app.R
import com.salati.app.ui.common.SalatiTopBar
import com.salati.app.ui.navigation.Routes

private data class MoreItem(val label: Int, val icon: ImageVector, val route: String)

@Composable
fun MoreScreen(onOpen: (String) -> Unit) {
    val items = listOf(
        MoreItem(R.string.nav_qibla, Icons.Outlined.Explore, Routes.QIBLA),
        MoreItem(R.string.hadith_title, Icons.Outlined.AutoStories, Routes.HADITH),
        MoreItem(R.string.setup_title, Icons.Outlined.NotificationsActive, Routes.setup(false)),
        MoreItem(R.string.settings_title, Icons.Outlined.Settings, Routes.SETTINGS),
    )
    Scaffold(topBar = { SalatiTopBar(stringResource(R.string.nav_more)) }) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(items) { item ->
                Card(
                    onClick = { onOpen(item.route) },
                    modifier = Modifier.aspectRatio(1.15f),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                ) {
                    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.SpaceBetween) {
                        Box(
                            Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center,
                        ) { Icon(item.icon, null, tint = MaterialTheme.colorScheme.primary) }
                        Text(stringResource(item.label), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Start)
                    }
                }
            }
        }
    }
}
