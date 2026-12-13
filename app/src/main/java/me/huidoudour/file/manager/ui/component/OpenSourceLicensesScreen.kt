package me.huidoudour.file.manager.ui.component

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.huidoudour.file.manager.R

/**
 * 开源许可页 — 照搬 Dtool 的 OpenSourceLicensesScreen:
 * 列出项目使用的开源库及其许可协议。
 */
@Composable
fun OpenSourceLicensesScreen(onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.settings_open_source_licenses),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(licenseItems) { item ->
                LicenseCard(item)
            }
        }
    }
}

private data class LicenseItem(
    @StringRes val nameRes: Int,
    val license: String,
    @StringRes val descriptionRes: Int
)

/**
 * 项目依赖的开源库列表（以 release 实际使用为准）。
 * 库名与协议为专有名词不做本地化；描述文本走字符串资源，跟随当前语言。
 */
private val licenseItems = listOf(
    LicenseItem(R.string.license_name_compose, "Apache License 2.0", R.string.license_desc_compose),
    LicenseItem(R.string.license_name_material3, "Apache License 2.0", R.string.license_desc_material3),
    LicenseItem(R.string.license_name_androidx, "Apache License 2.0", R.string.license_desc_androidx),
    LicenseItem(R.string.license_name_kotlin, "Apache License 2.0", R.string.license_desc_kotlin),
    LicenseItem(R.string.license_name_coroutines, "Apache License 2.0", R.string.license_desc_coroutines),
    LicenseItem(R.string.license_name_coil, "Apache License 2.0", R.string.license_desc_coil),
    LicenseItem(R.string.license_name_media3, "Apache License 2.0", R.string.license_desc_media3),
    LicenseItem(R.string.license_name_sora, "LGPL v2.1", R.string.license_desc_sora),
    LicenseItem(R.string.license_name_ffmpeg, "LGPL 3.0", R.string.license_desc_ffmpeg),
    LicenseItem(R.string.license_name_apksig, "Apache License 2.0", R.string.license_desc_apksig),
    LicenseItem(R.string.license_name_acra, "Apache License 2.0", R.string.license_desc_acra),
    LicenseItem(R.string.license_name_xcrash, "MIT License", R.string.license_desc_xcrash),
    LicenseItem(R.string.license_name_sqlite, "Public Domain", R.string.license_desc_sqlite),
    LicenseItem(R.string.license_name_libarchive, "Apache License 2.0", R.string.license_desc_libarchive),
    LicenseItem(R.string.license_name_dtool, "MIT License", R.string.license_desc_dtool)
)

@Composable
private fun LicenseCard(item: LicenseItem) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Text(
                text = stringResource(item.nameRes),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = item.license,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )
            if (item.descriptionRes != 0) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(item.descriptionRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
