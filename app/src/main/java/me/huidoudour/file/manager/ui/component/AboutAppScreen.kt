package me.huidoudour.file.manager.ui.component

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.huidoudour.file.manager.R
import me.huidoudour.file.manager.icons.AppIcons

/**
 * 关于应用页 — 照搬 Dtool 的 AboutAppScreen:
 * 头像 + 贡献者信息 + 项目技术栈徽标。
 */
@Composable
fun AboutAppScreen(onBack: () -> Unit) {
    val context = LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.about_app_title),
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(16.dp))

            // ── 头像: 应用高清矢量图标 (launcher 前景铺满白底圆角容器) ──
            Box(
                modifier = Modifier
                    .size(120.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(Color.White),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_launcher_foreground),
                    contentDescription = "FileManager icon",
                    modifier = Modifier
                        .fillMaxSize()
                        .scale(1.5f)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "FileManager",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(32.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(24.dp))

            // ── 贡献者 ──
            Text(
                text = stringResource(R.string.about_contributors_label),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(16.dp))

            ContributorRow(
                name = stringResource(R.string.about_contributor_2),
                githubUrl = "https://github.com/2249807346",
                onGitHubClick = { url ->
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                }
            )
            Spacer(modifier = Modifier.height(12.dp))
            ContributorRow(
                name = stringResource(R.string.about_contributor_1),
                githubUrl = "https://github.com/huidoudour",
                iconRes = AppIcons.butterfly,
                onGitHubClick = { url ->
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                }
            )

            // 技术徽标推到页面底部 (照搬 Dtool: weight 占满剩余空间)
            Spacer(modifier = Modifier.weight(1f))

            // ── 技术徽标 (Kotlin → Gradle → Android Studio → Jetpack Compose) ──
            TechBadge(
                iconRes = AppIcons.kotlin,
                contentDescription = stringResource(R.string.badge_kotlin),
                name = stringResource(R.string.badge_kotlin),
                nameColor = Color(0xFF7F52FF)
            )
            TechBadge(
                iconRes = AppIcons.gradle,
                contentDescription = stringResource(R.string.badge_gradle),
                name = stringResource(R.string.badge_gradle),
                nameColor = Color(0xFF02303A)
            )
            TechBadge(
                iconRes = AppIcons.androidStudio,
                contentDescription = stringResource(R.string.badge_android_studio),
                name = stringResource(R.string.badge_android_studio),
                nameColor = Color(0xFF3DDC84)
            )
            TechBadge(
                iconRes = AppIcons.compose,
                contentDescription = stringResource(R.string.badge_compose),
                name = stringResource(R.string.badge_compose),
                nameColor = Color(0xFF4285F4)
            )
        }
    }
}

/**
 * 贡献者行 (图标 + 用户名, 点击打开主页)
 *
 * @param iconRes 行首图标, 默认 GitHub 图标 (huidoudour 使用蝴蝶图标)
 */
@Composable
private fun ContributorRow(
    name: String,
    githubUrl: String,
    onGitHubClick: (String) -> Unit,
    iconRes: Int = AppIcons.github
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onGitHubClick(githubUrl) },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = "GitHub",
            modifier = Modifier.size(24.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = name,
            style = MaterialTheme.typography.bodyLarge
        )
    }
}

/**
 * 技术徽标 (图标 + 品牌色名称, 居中显示 — 与 Dtool 参考项目一致)
 * 图标使用官方品牌矢量图 (品牌配色, 非 UI 主题色)
 */
@Composable
private fun TechBadge(
    iconRes: Int,
    contentDescription: String,
    name: String,
    nameColor: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            modifier = Modifier.size(32.dp),
            tint = Color.Unspecified
        )

        Spacer(modifier = Modifier.width(12.dp))

        Text(
            text = name,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = nameColor
        )
    }
}
