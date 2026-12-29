package com.happypuppy.taximeter.presentation.about

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.happypuppy.taximeter.BuildConfig
import com.happypuppy.taximeter.R
import com.happypuppy.taximeter.ui.theme.MeterBackground
import com.happypuppy.taximeter.ui.theme.MeterButtonTeal
import com.happypuppy.taximeter.ui.theme.MeterDigitAmber
import com.happypuppy.taximeter.ui.theme.MeterGlassBorderLight
import com.happypuppy.taximeter.ui.theme.MeterLabelGray
import com.happypuppy.taximeter.ui.theme.MeterLabelWhite
import com.happypuppy.taximeter.ui.theme.MeterPanelBackground
import com.happypuppy.taximeter.ui.theme.TaxiMeterTheme
import com.happypuppy.taximeter.ui.theme.tabular
import kotlinx.coroutines.launch

const val ABOUT_STUDIO_LOGO_TAG = "about_studio_logo"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(
    ratesDataVersion: Int?,
    ratesVerifiedOn: String?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onRateApp: (() -> Unit)? = null,
    onPrivacyPolicyLaunch: ((url: String, onUnavailable: () -> Unit) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var showPrivacyDialog by rememberSaveable { mutableStateOf(false) }
    var showLicensesDialog by rememberSaveable { mutableStateOf(false) }

    val (versionName, versionCode) = remember(context) { resolveInstalledVersion(context) }
    val privacyPolicyUrl = stringResource(R.string.about_privacy_policy_url)
    val storeUnavailableMessage = stringResource(R.string.about_store_unavailable)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MeterBackground,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.about_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MeterLabelWhite
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResource(R.string.nav_back_content_description),
                            tint = MeterLabelWhite
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MeterPanelBackground)
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 840.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(8.dp))

                TaxiMeterAppIcon()

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = MeterLabelWhite,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() }
                )

                Spacer(modifier = Modifier.height(8.dp))

                Surface(
                    shape = CircleShape,
                    color = MeterPanelBackground,
                    border = BorderStroke(1.dp, MeterGlassBorderLight)
                ) {
                    Text(
                        text = stringResource(
                            R.string.about_version_format,
                            versionName,
                            versionCode
                        ),
                        style = MaterialTheme.typography.labelMedium.tabular(),
                        color = MeterLabelGray,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = stringResource(R.string.about_tagline),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MeterLabelGray,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )

                Spacer(modifier = Modifier.height(12.dp))

                Surface(
                    shape = CircleShape,
                    color = MeterButtonTeal.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, MeterButtonTeal.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_shield),
                            contentDescription = null,
                            tint = MeterButtonTeal,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.about_trust_badge),
                            style = MaterialTheme.typography.labelMedium,
                            color = MeterButtonTeal
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MeterPanelBackground, RoundedCornerShape(16.dp))
                        .border(1.dp, MeterGlassBorderLight, RoundedCornerShape(16.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.disclaimer_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MeterDigitAmber,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.about_disclaimer),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MeterLabelWhite
                    )
                    if (ratesDataVersion != null && !ratesVerifiedOn.isNullOrBlank()) {
                        Text(
                            text = stringResource(
                                R.string.about_rates_dataset_format,
                                ratesDataVersion,
                                ratesVerifiedOn
                            ),
                            style = MaterialTheme.typography.labelLarge.tabular(),
                            color = MeterDigitAmber
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MeterPanelBackground,
                    border = BorderStroke(1.dp, MeterGlassBorderLight)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        AboutLinkRow(
                            title = stringResource(R.string.about_privacy_policy),
                            iconRes = R.drawable.ic_policy,
                            onClick = {
                                val onUnavailable = { showPrivacyDialog = true }
                                if (onPrivacyPolicyLaunch != null) {
                                    onPrivacyPolicyLaunch(privacyPolicyUrl, onUnavailable)
                                } else {
                                    openPrivacyPolicy(context, privacyPolicyUrl, onUnavailable)
                                }
                            }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MeterGlassBorderLight
                        )
                        AboutLinkRow(
                            title = stringResource(R.string.about_rate_app),
                            iconRes = R.drawable.ic_star,
                            onClick = {
                                if (onRateApp != null) {
                                    onRateApp()
                                } else {
                                    openPlayStore(context) {
                                        scope.launch {
                                            snackbarHostState.showSnackbar(storeUnavailableMessage)
                                        }
                                    }
                                }
                            }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MeterGlassBorderLight
                        )
                        AboutLinkRow(
                            title = stringResource(R.string.about_licenses_title),
                            iconRes = R.drawable.ic_code,
                            onClick = { showLicensesDialog = true }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                Image(
                    painter = painterResource(R.drawable.happy_puppy_logo_badge),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(72.dp)
                        .testTag(ABOUT_STUDIO_LOGO_TAG)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.about_studio_brand),
                    style = MaterialTheme.typography.labelLarge,
                    color = MeterLabelGray,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.about_copyright),
                    style = MaterialTheme.typography.bodySmall,
                    color = MeterLabelGray,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            containerColor = MeterPanelBackground,
            title = {
                Text(
                    text = stringResource(R.string.about_privacy_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MeterLabelWhite
                )
            },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        text = stringResource(R.string.about_privacy_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MeterLabelWhite
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showPrivacyDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        text = stringResource(R.string.about_dialog_close),
                        color = MeterButtonTeal
                    )
                }
            }
        )
    }

    if (showLicensesDialog) {
        AlertDialog(
            onDismissRequest = { showLicensesDialog = false },
            containerColor = MeterPanelBackground,
            title = {
                Text(
                    text = stringResource(R.string.about_licenses_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MeterLabelWhite
                )
            },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        text = stringResource(R.string.about_licenses_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MeterLabelWhite
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showLicensesDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        text = stringResource(R.string.about_dialog_close),
                        color = MeterButtonTeal
                    )
                }
            }
        )
    }
}

@Composable
private fun TaxiMeterAppIcon(modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .size(64.dp)
            .clip(shape)
            .border(1.dp, MeterGlassBorderLight, shape),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(R.drawable.ic_launcher_background),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Image(
            painter = painterResource(R.mipmap.ic_launcher_foreground),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(scaleX = 1.35f, scaleY = 1.35f)
        )
    }
}

@Composable
private fun AboutLinkRow(
    title: String,
    @DrawableRes iconRes: Int,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = MeterButtonTeal,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MeterLabelWhite,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Icon(
            painter = painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            tint = MeterLabelGray,
            modifier = Modifier.size(20.dp)
        )
    }
}

private fun resolveInstalledVersion(context: Context): Pair<String, Long> {
    return try {
        val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.PackageInfoFlags.of(0L)
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0)
        }
        val name = packageInfo.versionName ?: BuildConfig.VERSION_NAME
        val code = packageInfo.longVersionCode
        name to code
    } catch (_: Exception) {
        BuildConfig.VERSION_NAME to BuildConfig.VERSION_CODE.toLong()
    }
}

private fun openPrivacyPolicy(
    context: Context,
    url: String,
    onUnavailable: () -> Unit
) {
    openPrivacyPolicy(
        url = url,
        launchUri = { uri ->
            context.startActivity(
                Intent(Intent.ACTION_VIEW, uri.toUri()).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        },
        onUnavailable = onUnavailable
    )
}

internal fun openPrivacyPolicy(
    url: String,
    launchUri: (String) -> Unit,
    onUnavailable: () -> Unit
) {
    val trimmed = url.trim()
    if (!trimmed.startsWith("https://") && !trimmed.startsWith("http://")) {
        onUnavailable()
        return
    }
    try {
        launchUri(trimmed)
    } catch (_: ActivityNotFoundException) {
        onUnavailable()
    } catch (_: SecurityException) {
        onUnavailable()
    }
}

private fun openPlayStore(
    context: Context,
    onError: () -> Unit
) {
    openPlayStore(
        packageName = context.packageName,
        launchUri = { uri ->
            context.startActivity(
                Intent(Intent.ACTION_VIEW, uri.toUri()).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        },
        onError = onError
    )
}

internal fun openPlayStore(
    packageName: String,
    launchUri: (String) -> Unit,
    onError: () -> Unit
) {
    try {
        launchUri("market://details?id=$packageName")
    } catch (_: ActivityNotFoundException) {
        try {
            launchUri("https://play.google.com/store/apps/details?id=$packageName")
        } catch (_: ActivityNotFoundException) {
            onError()
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0A0A0A)
@Composable
private fun AboutScreenPreview() {
    TaxiMeterTheme {
        AboutScreen(
            ratesDataVersion = 1,
            ratesVerifiedOn = "2026-12-08",
            onBack = {}
        )
    }
}
