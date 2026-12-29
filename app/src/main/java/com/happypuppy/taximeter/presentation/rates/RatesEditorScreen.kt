package com.happypuppy.taximeter.presentation.rates

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.happypuppy.taximeter.R
import com.happypuppy.taximeter.domain.models.CityRate
import com.happypuppy.taximeter.domain.models.DistanceUnit
import com.happypuppy.taximeter.domain.models.SurchargeType
import com.happypuppy.taximeter.ui.theme.MeterBackground
import com.happypuppy.taximeter.ui.theme.MeterBezelInner
import com.happypuppy.taximeter.ui.theme.MeterButtonTeal
import com.happypuppy.taximeter.ui.theme.MeterControlBorder
import com.happypuppy.taximeter.ui.theme.MeterDigitAmber
import com.happypuppy.taximeter.ui.theme.MeterForHireRed
import com.happypuppy.taximeter.ui.theme.MeterGlassBackground
import com.happypuppy.taximeter.ui.theme.MeterGlassBorderLight
import com.happypuppy.taximeter.ui.theme.MeterHiredGreen
import com.happypuppy.taximeter.ui.theme.MeterLabelGray
import com.happypuppy.taximeter.ui.theme.MeterLabelWhite
import com.happypuppy.taximeter.ui.theme.MeterPanelBackground
import com.happypuppy.taximeter.ui.theme.MeterPlaqueText
import com.happypuppy.taximeter.ui.theme.isLargeFontScale
import com.happypuppy.taximeter.ui.theme.tabular
import com.happypuppy.taximeter.utils.RateField
import com.happypuppy.taximeter.utils.RateValidationError
import com.happypuppy.taximeter.utils.RateValidator
import com.happypuppy.taximeter.utils.SurchargeDraft
import kotlinx.coroutines.launch

/**
 * Action callbacks bundled so [RatesEditorContent] is stateless and testable without Hilt.
 */
data class RatesEditorActions(
    val onCityNameChange: (String) -> Unit = {},
    val onCountryCodeChange: (String) -> Unit = {},
    val onCurrencyChange: (String) -> Unit = {},
    val onBaseFareChange: (String) -> Unit = {},
    val onDistanceUnitChange: (DistanceUnit) -> Unit = {},
    val onPerDistanceRateChange: (String) -> Unit = {},
    val onPerMinuteWaitChange: (String) -> Unit = {},
    val onSpeedThresholdChange: (String) -> Unit = {},
    val onMinimumFareChange: (String) -> Unit = {},
    val onIncludedInitialDistanceChange: (String) -> Unit = {},
    val onToggleSurchargeActive: (Int, Boolean) -> Unit = { _, _ -> },
    val onAddSurcharge: (
        name: String,
        type: SurchargeType,
        value: String,
        startTime: String,
        endTime: String,
        daysOfWeek: String
    ) -> Unit = { _, _, _, _, _, _ -> },
    val onUpdateSurcharge: (SurchargeDraft) -> Unit = {},
    val onDeleteSurcharge: (Int) -> Unit = {},
    val onSave: () -> Unit = {},
    val onResetToDefault: () -> Unit = {},
    val onDeleteCity: () -> Unit = {},
    val onClearTransientFlags: () -> Unit = {}
)

/**
 * Stateful Hilt entry point for editing a city's fare rates and surcharges.
 */
@Composable
fun RatesEditorScreen(
    cityId: Int,
    isTripActive: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RatesEditorViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnBack by rememberUpdatedState(onBack)

    LaunchedEffect(cityId) {
        viewModel.loadCity(cityId)
    }

    LaunchedEffect(uiState.savedSuccessfully, uiState.deletedSuccessfully) {
        if (uiState.savedSuccessfully || uiState.deletedSuccessfully) {
            viewModel.clearTransientFlags()
            currentOnBack()
        }
    }

    RatesEditorContent(
        state = uiState,
        isTripActive = isTripActive,
        actions = RatesEditorActions(
            onCityNameChange = viewModel::onCityNameChange,
            onCountryCodeChange = viewModel::onCountryCodeChange,
            onCurrencyChange = viewModel::onCurrencyChange,
            onBaseFareChange = viewModel::onBaseFareChange,
            onDistanceUnitChange = viewModel::onDistanceUnitChange,
            onPerDistanceRateChange = viewModel::onPerDistanceRateChange,
            onPerMinuteWaitChange = viewModel::onPerMinuteWaitChange,
            onSpeedThresholdChange = viewModel::onSpeedThresholdChange,
            onMinimumFareChange = viewModel::onMinimumFareChange,
            onIncludedInitialDistanceChange = viewModel::onIncludedInitialDistanceChange,
            onToggleSurchargeActive = viewModel::onToggleSurchargeActive,
            onAddSurcharge = viewModel::onAddSurcharge,
            onUpdateSurcharge = viewModel::onUpdateSurcharge,
            onDeleteSurcharge = viewModel::onDeleteSurcharge,
            onSave = viewModel::saveChanges,
            onResetToDefault = viewModel::resetToDefault,
            onDeleteCity = viewModel::deleteCustomCity,
            onClearTransientFlags = viewModel::clearTransientFlags
        ),
        onBack = onBack,
        modifier = modifier
    )
}

/**
 * Stateless rates editor UI matching TaxiMeter's dark hardware palette.
 */
@Composable
fun RatesEditorContent(
    state: RatesEditorUiState,
    isTripActive: Boolean,
    actions: RatesEditorActions,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val browserUnavailableMessage = stringResource(R.string.rates_browser_unavailable)
    var showAddSurchargeDialog by rememberSaveable { mutableStateOf(false) }
    var showResetConfirmDialog by rememberSaveable { mutableStateOf(false) }
    var showDeleteConfirmDialog by rememberSaveable { mutableStateOf(false) }

    val city = state.city
    val isCustomCity = state.isNewCity || (city != null && !state.hasBundledDefault)
    val hasEditableTarget = state.isNewCity || city != null
    val isEditable = !isTripActive && !state.isSaving && hasEditableTarget
    val canSave = isEditable && state.validation.isValid
    val effectiveCurrency = if (isCustomCity) {
        state.draft.currency.trim().ifBlank { "$" }
    } else {
        city?.currency.orEmpty().ifBlank { "$" }
    }
    val effectiveCountryCode = if (isCustomCity) {
        state.draft.countryCode.trim().uppercase()
    } else {
        city?.countryCode.orEmpty()
    }
    val topBarTitle = when {
        state.isNewCity -> stringResource(R.string.rates_editor_new_city_title)
        city != null -> city.cityName
        else -> stringResource(R.string.rates_editor_default_title)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MeterBackground)
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            RatesEditorTopBar(
            cityName = topBarTitle,
            isUserEdited = !state.isNewCity && city?.isUserEdited == true,
            canSave = canSave,
            isSaving = state.isSaving,
            onBack = onBack,
            onSave = actions.onSave
        )
        HorizontalDivider(color = MeterGlassBorderLight, thickness = 1.dp)

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (isTripActive) {
                StatusBanner(
                    text = stringResource(R.string.rates_trip_active_readonly_notice),
                    accentColor = MeterDigitAmber
                )
            }

            state.errorMessageRes?.let { messageRes ->
                StatusBanner(
                    text = stringResource(messageRes),
                    accentColor = MeterForHireRed,
                    onDismiss = actions.onClearTransientFlags
                )
            }

            if (state.resetSuccessfully) {
                StatusBanner(
                    text = stringResource(R.string.rates_reset_success_message),
                    accentColor = MeterHiredGreen,
                    onDismiss = actions.onClearTransientFlags
                )
            }

            if (!hasEditableTarget) {
                if (state.errorMessageRes == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.rates_loading_message),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MeterLabelGray
                        )
                    }
                }
            } else {
                if (isCustomCity) {
                    CityIdentityCard(
                        state = state,
                        isEditable = isEditable,
                        onCityNameChange = actions.onCityNameChange,
                        onCountryCodeChange = actions.onCountryCodeChange,
                        onCurrencyChange = actions.onCurrencyChange
                    )
                }

                FareTariffCard(
                    currency = effectiveCurrency,
                    countryCode = effectiveCountryCode,
                    state = state,
                    isEditable = isEditable,
                    actions = actions
                )

                SurchargesCard(
                    currency = effectiveCurrency,
                    surcharges = state.surcharges,
                    surchargeErrors = state.validation.surchargeErrors,
                    isEditable = isEditable,
                    onAddClick = { showAddSurchargeDialog = true },
                    onToggleActive = actions.onToggleSurchargeActive,
                    onDelete = actions.onDeleteSurcharge
                )

                if (city != null && (city.verifiedOn.isNotBlank() || city.sourceUrl.isNotBlank())) {
                    SourceAttributionCard(
                        verifiedOn = city.verifiedOn,
                        sourceUrl = city.sourceUrl,
                        onOpenUrl = { url ->
                            openUrlSafely(context, url) {
                                scope.launch {
                                    snackbarHostState.showSnackbar(browserUnavailableMessage)
                                }
                            }
                        }
                    )
                }

                if (city != null && state.hasBundledDefault && city.isUserEdited) {
                    OutlinedButton(
                        onClick = { showResetConfirmDialog = true },
                        enabled = isEditable,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isEditable) MeterDigitAmber else MeterGlassBorderLight
                        ),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MeterDigitAmber,
                            disabledContentColor = MeterLabelGray
                        ),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.rates_reset_to_default_action),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                if (city != null && !state.isNewCity && !state.hasBundledDefault) {
                    OutlinedButton(
                        onClick = { showDeleteConfirmDialog = true },
                        enabled = isEditable,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isEditable) MeterForHireRed else MeterGlassBorderLight
                        ),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MeterForHireRed,
                            disabledContentColor = MeterLabelGray
                        ),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_delete),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(ButtonDefaults.IconSpacing))
                        Text(
                            text = stringResource(R.string.rates_delete_city_action),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .imePadding()
        )
    }

    if (showAddSurchargeDialog && hasEditableTarget) {
        AddSurchargeDialog(
            currency = effectiveCurrency,
            onDismiss = { showAddSurchargeDialog = false },
            onConfirm = { name, type, value, startTime, endTime, daysOfWeek ->
                actions.onAddSurcharge(name, type, value, startTime, endTime, daysOfWeek)
                showAddSurchargeDialog = false
            }
        )
    }

    if (showDeleteConfirmDialog && city != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            containerColor = MeterPanelBackground,
            titleContentColor = MeterLabelWhite,
            textContentColor = MeterPlaqueText,
            title = {
                Text(
                    text = stringResource(R.string.rates_delete_dialog_title),
                    style = MaterialTheme.typography.titleMedium
                )
            },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        text = stringResource(R.string.rates_delete_dialog_body, city.cityName),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirmDialog = false
                        actions.onDeleteCity()
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MeterForHireRed,
                        contentColor = MeterLabelWhite
                    )
                ) {
                    Text(
                        text = stringResource(R.string.rates_delete_confirm_action),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteConfirmDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp),
                    colors = ButtonDefaults.textButtonColors(contentColor = MeterLabelWhite)
                ) {
                    Text(
                        text = stringResource(R.string.rates_cancel_action),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        )
    }

    if (showResetConfirmDialog && city != null) {
        AlertDialog(
            onDismissRequest = { showResetConfirmDialog = false },
            containerColor = MeterPanelBackground,
            titleContentColor = MeterLabelWhite,
            textContentColor = MeterPlaqueText,
            title = {
                Text(
                    text = stringResource(R.string.rates_reset_dialog_title),
                    style = MaterialTheme.typography.titleMedium
                )
            },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        text = stringResource(R.string.rates_reset_dialog_body, city.cityName),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResetConfirmDialog = false
                        actions.onResetToDefault()
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MeterDigitAmber,
                        contentColor = MeterBackground
                    )
                ) {
                    Text(
                        text = stringResource(R.string.rates_reset_confirm_action),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showResetConfirmDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp),
                    colors = ButtonDefaults.textButtonColors(contentColor = MeterLabelWhite)
                ) {
                    Text(
                        text = stringResource(R.string.rates_cancel_action),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        )
    }
}

@Composable
private fun RatesEditorTopBar(
    cityName: String,
    isUserEdited: Boolean,
    canSave: Boolean,
    isSaving: Boolean,
    onBack: () -> Unit,
    onSave: () -> Unit
) {
    val isLargeFont = isLargeFontScale()

    @Composable
    fun EditedBadge() {
        Box(
            modifier = Modifier
                .background(
                    color = MeterDigitAmber.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(4.dp)
                )
                .border(
                    width = 1.dp,
                    color = MeterDigitAmber,
                    shape = RoundedCornerShape(4.dp)
                )
                .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            Text(
                text = stringResource(R.string.city_picker_edited_badge),
                style = MaterialTheme.typography.labelSmall,
                color = MeterDigitAmber,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp
            )
        }
    }

    @Composable
    fun SaveButton() {
        Button(
            onClick = onSave,
            enabled = canSave,
            modifier = Modifier.heightIn(min = 48.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MeterButtonTeal,
                contentColor = MeterBackground,
                disabledContainerColor = MeterGlassBorderLight,
                disabledContentColor = MeterLabelGray
            ),
            shape = RoundedCornerShape(8.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
        ) {
            if (!isSaving) {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.size(ButtonDefaults.IconSpacing))
            }
            Text(
                text = stringResource(
                    if (isSaving) R.string.rates_saving_action else R.string.rates_save_action
                ),
                style = MaterialTheme.typography.labelLarge
            )
        }
    }

    if (isLargeFont) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MeterPanelBackground)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_back),
                        contentDescription = stringResource(R.string.nav_back_content_description),
                        tint = MeterLabelWhite
                    )
                }
                Text(
                    text = cityName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MeterLabelWhite,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isUserEdited) {
                    EditedBadge()
                }
                Spacer(modifier = Modifier.weight(1f))
                SaveButton()
            }
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MeterPanelBackground)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_back),
                    contentDescription = stringResource(R.string.nav_back_content_description),
                    tint = MeterLabelWhite
                )
            }

            FlowRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = cityName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MeterLabelWhite,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (isUserEdited) {
                    EditedBadge()
                }
            }

            SaveButton()
        }
    }
}

@Composable
private fun StatusBanner(
    text: String,
    accentColor: Color,
    onDismiss: (() -> Unit)? = null
) {
    val isLargeFont = isLargeFontScale()
    val bannerModifier = Modifier
        .fillMaxWidth()
        .background(
            color = accentColor.copy(alpha = 0.14f),
            shape = RoundedCornerShape(8.dp)
        )
        .border(
            width = 1.dp,
            color = accentColor,
            shape = RoundedCornerShape(8.dp)
        )
        .padding(horizontal = 12.dp, vertical = 10.dp)
        .semantics { liveRegion = LiveRegionMode.Polite }

    if (isLargeFont) {
        Column(
            modifier = bannerModifier,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MeterLabelWhite
            )
            if (onDismiss != null) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.End)
                        .size(48.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.error_dismiss_action),
                        tint = accentColor
                    )
                }
            }
        }
    } else {
        Row(
            modifier = bannerModifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MeterLabelWhite,
                modifier = Modifier.weight(1f)
            )
            if (onDismiss != null) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.error_dismiss_action),
                        tint = accentColor
                    )
                }
            }
        }
    }
}

@Composable
private fun CityIdentityCard(
    state: RatesEditorUiState,
    isEditable: Boolean,
    onCityNameChange: (String) -> Unit,
    onCountryCodeChange: (String) -> Unit,
    onCurrencyChange: (String) -> Unit
) {
    val draft = state.draft
    val cityNameError = state.validation.cityNameError?.toLocalizedMessage()
    val currencyError = state.validation.currencyError?.toLocalizedMessage()

    EditorSectionCard(title = stringResource(R.string.rates_section_city_details)) {
        OutlinedTextField(
            value = draft.cityName,
            onValueChange = onCityNameChange,
            label = { Text(text = stringResource(R.string.rates_field_city_name_label)) },
            enabled = isEditable,
            isError = cityNameError != null,
            singleLine = true,
            supportingText = if (cityNameError != null) {
                {
                    Text(
                        text = cityNameError,
                        color = MeterForHireRed,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            } else {
                null
            },
            colors = rateFieldColors(),
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = draft.countryCode,
            onValueChange = onCountryCodeChange,
            label = { Text(text = stringResource(R.string.rates_field_country_code_label)) },
            enabled = isEditable,
            singleLine = true,
            colors = rateFieldColors(),
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = draft.currency,
            onValueChange = onCurrencyChange,
            label = { Text(text = stringResource(R.string.rates_field_currency_label)) },
            enabled = isEditable,
            isError = currencyError != null,
            singleLine = true,
            supportingText = if (currencyError != null) {
                {
                    Text(
                        text = currencyError,
                        color = MeterForHireRed,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            } else {
                null
            },
            colors = rateFieldColors(),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun FareTariffCard(
    currency: String,
    countryCode: String,
    state: RatesEditorUiState,
    isEditable: Boolean,
    actions: RatesEditorActions
) {
    val draft = state.draft
    val errors = state.validation.fieldErrors
    val distanceLabel = when (draft.distanceUnit) {
        DistanceUnit.MILE -> stringResource(R.string.rates_field_per_mile_label, currency)
        DistanceUnit.KM -> stringResource(R.string.rates_field_per_km_label, currency)
    }
    val speedLabel = when (draft.distanceUnit) {
        DistanceUnit.MILE -> stringResource(R.string.rates_field_speed_threshold_mph_label)
        DistanceUnit.KM -> stringResource(R.string.rates_field_speed_threshold_kmh_label)
    }
    val trailingText = if (countryCode.isBlank()) {
        currency
    } else {
        stringResource(
            R.string.rates_country_currency_format,
            countryCode,
            currency
        )
    }

    EditorSectionCard(
        title = stringResource(R.string.rates_section_fare_tariff),
        trailingText = trailingText
    ) {
        Text(
            text = stringResource(R.string.rates_distance_unit_label),
            style = MaterialTheme.typography.labelMedium,
            color = MeterPlaqueText
        )

        UnitTogglePair(
            firstLabel = stringResource(R.string.rates_unit_mile_label),
            firstSelected = draft.distanceUnit == DistanceUnit.MILE,
            onFirstClick = { actions.onDistanceUnitChange(DistanceUnit.MILE) },
            secondLabel = stringResource(R.string.rates_unit_km_label),
            secondSelected = draft.distanceUnit == DistanceUnit.KM,
            onSecondClick = { actions.onDistanceUnitChange(DistanceUnit.KM) },
            enabled = isEditable
        )

        RateNumberField(
            label = stringResource(R.string.rates_field_base_fare_label, currency),
            value = draft.baseFare,
            error = errors[RateField.BASE_FARE]?.toLocalizedMessage(),
            enabled = isEditable,
            onValueChange = actions.onBaseFareChange
        )

        RateNumberField(
            label = distanceLabel,
            value = draft.perDistanceRate,
            error = errors[RateField.PER_DISTANCE_RATE]?.toLocalizedMessage(),
            enabled = isEditable,
            onValueChange = actions.onPerDistanceRateChange
        )

        RateNumberField(
            label = stringResource(R.string.rates_field_wait_rate_label, currency),
            value = draft.perMinuteWait,
            error = errors[RateField.PER_MINUTE_WAIT]?.toLocalizedMessage(),
            enabled = isEditable,
            onValueChange = actions.onPerMinuteWaitChange
        )

        RateNumberField(
            label = speedLabel,
            value = draft.speedThreshold,
            error = errors[RateField.SPEED_THRESHOLD]?.toLocalizedMessage(),
            enabled = isEditable,
            onValueChange = actions.onSpeedThresholdChange
        )

        RateNumberField(
            label = stringResource(R.string.rates_field_minimum_fare_label, currency),
            value = draft.minimumFare,
            error = errors[RateField.MINIMUM_FARE]?.toLocalizedMessage(),
            enabled = isEditable,
            onValueChange = actions.onMinimumFareChange
        )

        RateNumberField(
            label = stringResource(R.string.rates_field_included_distance_label),
            value = draft.includedInitialDistanceMeters,
            error = errors[RateField.INCLUDED_INITIAL_DISTANCE]?.toLocalizedMessage(),
            enabled = isEditable,
            onValueChange = actions.onIncludedInitialDistanceChange
        )
    }
}

@Composable
private fun UnitTogglePair(
    firstLabel: String,
    firstSelected: Boolean,
    onFirstClick: () -> Unit,
    secondLabel: String,
    secondSelected: Boolean,
    onSecondClick: () -> Unit,
    enabled: Boolean
) {
    if (isLargeFontScale()) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            UnitToggleButton(
                label = firstLabel,
                selected = firstSelected,
                enabled = enabled,
                onClick = onFirstClick,
                modifier = Modifier.fillMaxWidth()
            )
            UnitToggleButton(
                label = secondLabel,
                selected = secondSelected,
                enabled = enabled,
                onClick = onSecondClick,
                modifier = Modifier.fillMaxWidth()
            )
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            UnitToggleButton(
                label = firstLabel,
                selected = firstSelected,
                enabled = enabled,
                onClick = onFirstClick,
                modifier = Modifier.weight(1f)
            )
            UnitToggleButton(
                label = secondLabel,
                selected = secondSelected,
                enabled = enabled,
                onClick = onSecondClick,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun UnitToggleButton(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor = if (selected) MeterButtonTeal else MeterGlassBackground
    val contentColor = if (selected) MeterBackground else MeterLabelWhite
    val borderColor = if (selected) MeterButtonTeal else MeterControlBorder

    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .heightIn(min = 48.dp)
            .semantics { this.selected = selected },
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, borderColor),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = if (selected) MeterButtonTeal.copy(alpha = 0.4f) else MeterBezelInner,
            disabledContentColor = MeterLabelGray
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun RateNumberField(
    label: String,
    value: String,
    error: String?,
    enabled: Boolean,
    onValueChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(text = label) },
        enabled = enabled,
        isError = error != null,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.tabular(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        supportingText = if (error != null) {
            {
                Text(
                    text = error,
                    color = MeterForHireRed,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        } else {
            null
        },
        colors = rateFieldColors(),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun SurchargesCard(
    currency: String,
    surcharges: List<SurchargeDraft>,
    surchargeErrors: Map<Int, RateValidationError>,
    isEditable: Boolean,
    onAddClick: () -> Unit,
    onToggleActive: (Int, Boolean) -> Unit,
    onDelete: (Int) -> Unit
) {
    EditorSectionCard(
        title = stringResource(R.string.rates_section_surcharges),
        trailingContent = {
            OutlinedButton(
                onClick = onAddClick,
                enabled = isEditable,
                modifier = Modifier.heightIn(min = 48.dp),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isEditable) MeterButtonTeal else MeterGlassBorderLight
                ),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MeterButtonTeal,
                    disabledContentColor = MeterLabelGray
                ),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_add),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.size(ButtonDefaults.IconSpacing))
                Text(
                    text = stringResource(R.string.rates_add_surcharge_action),
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
    ) {
        if (surcharges.isEmpty()) {
            Text(
                text = stringResource(R.string.rates_no_surcharges_message),
                style = MaterialTheme.typography.bodyMedium,
                color = MeterLabelGray
            )
        } else {
            surcharges.forEachIndexed { index, surcharge ->
                if (index > 0) {
                    HorizontalDivider(color = MeterGlassBorderLight, thickness = 1.dp)
                }
                SurchargeRow(
                    currency = currency,
                    surcharge = surcharge,
                    error = surchargeErrors[surcharge.localId]?.toLocalizedMessage(),
                    isEditable = isEditable,
                    onToggleActive = { active -> onToggleActive(surcharge.localId, active) },
                    onDelete = { onDelete(surcharge.localId) }
                )
            }
        }
    }
}

@Composable
private fun SurchargeRow(
    currency: String,
    surcharge: SurchargeDraft,
    error: String?,
    isEditable: Boolean,
    onToggleActive: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    val formattedValue = when (surcharge.type) {
        SurchargeType.FIXED -> stringResource(
            R.string.rates_surcharge_fixed_format,
            currency,
            surcharge.value
        )
        SurchargeType.PERCENTAGE -> stringResource(
            R.string.rates_surcharge_percent_format,
            surcharge.value
        )
    }
    val windowText = if (surcharge.startTime.isNotBlank() && surcharge.endTime.isNotBlank()) {
        stringResource(R.string.rates_surcharge_window_format, surcharge.startTime, surcharge.endTime)
    } else {
        null
    }
    val daysText = if (surcharge.daysOfWeek.isNotBlank()) {
        stringResource(R.string.rates_surcharge_days_format, surcharge.daysOfWeek)
    } else {
        null
    }
    val summaryParts = listOfNotNull(formattedValue, windowText, daysText)
    val displayName = surcharge.name.ifBlank { stringResource(R.string.rates_unnamed_surcharge) }
    val actionTargetLabel = surcharge.name.ifBlank { stringResource(R.string.rates_default_surcharge_noun) }
    val toggleDescription = stringResource(R.string.rates_toggle_surcharge_cd, actionTargetLabel)

    val isLargeFont = isLargeFontScale()

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (isLargeFont) {
            Text(
                text = displayName,
                style = MaterialTheme.typography.titleSmall,
                color = if (surcharge.isActive) MeterLabelWhite else MeterLabelGray
            )
            Text(
                text = summaryParts.joinToString(" | "),
                style = MaterialTheme.typography.bodySmall.tabular(),
                color = MeterPlaqueText
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End
            ) {
                Box(
                    modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Switch(
                        checked = surcharge.isActive,
                        onCheckedChange = onToggleActive,
                        enabled = isEditable,
                        modifier = Modifier.semantics {
                            contentDescription = toggleDescription
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MeterBackground,
                            checkedTrackColor = MeterButtonTeal,
                            uncheckedThumbColor = MeterLabelGray,
                            uncheckedTrackColor = MeterGlassBackground,
                            uncheckedBorderColor = MeterControlBorder
                        )
                    )
                }

                IconButton(
                    onClick = onDelete,
                    enabled = isEditable,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_delete),
                        contentDescription = stringResource(
                            R.string.rates_remove_surcharge_cd,
                            actionTargetLabel
                        ),
                        tint = if (isEditable) MeterForHireRed else MeterLabelGray
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (surcharge.isActive) MeterLabelWhite else MeterLabelGray
                    )
                    Text(
                        text = summaryParts.joinToString(" | "),
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = MeterPlaqueText
                    )
                }

                Box(
                    modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Switch(
                        checked = surcharge.isActive,
                        onCheckedChange = onToggleActive,
                        enabled = isEditable,
                        modifier = Modifier.semantics {
                            contentDescription = toggleDescription
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MeterBackground,
                            checkedTrackColor = MeterButtonTeal,
                            uncheckedThumbColor = MeterLabelGray,
                            uncheckedTrackColor = MeterGlassBackground,
                            uncheckedBorderColor = MeterControlBorder
                        )
                    )
                }

                IconButton(
                    onClick = onDelete,
                    enabled = isEditable,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_delete),
                        contentDescription = stringResource(
                            R.string.rates_remove_surcharge_cd,
                            actionTargetLabel
                        ),
                        tint = if (isEditable) MeterForHireRed else MeterLabelGray
                    )
                }
            }
        }

        if (error != null) {
            Text(
                text = error,
                style = MaterialTheme.typography.bodySmall,
                color = MeterForHireRed
            )
        }
    }
}

@Composable
private fun SourceAttributionCard(
    verifiedOn: String,
    sourceUrl: String,
    onOpenUrl: (String) -> Unit
) {
    EditorSectionCard(title = stringResource(R.string.rates_section_source)) {
        if (verifiedOn.isNotBlank()) {
            Text(
                text = stringResource(R.string.rates_verified_on_format, verifiedOn),
                style = MaterialTheme.typography.bodyMedium.tabular(),
                color = MeterPlaqueText
            )
        }
        if (sourceUrl.isNotBlank()) {
            TextButton(
                onClick = { onOpenUrl(sourceUrl) },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                colors = ButtonDefaults.textButtonColors(contentColor = MeterButtonTeal),
                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 8.dp)
            ) {
                Text(
                    text = sourceUrl,
                    style = MaterialTheme.typography.bodySmall,
                    color = MeterButtonTeal,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun EditorSectionCard(
    title: String,
    trailingText: String? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MeterPanelBackground, RoundedCornerShape(10.dp))
            .border(1.dp, MeterGlassBorderLight, RoundedCornerShape(10.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (isLargeFontScale()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MeterDigitAmber,
                    letterSpacing = 1.2.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() }
                )
                if (trailingContent != null) {
                    trailingContent()
                } else if (trailingText != null) {
                    Text(
                        text = trailingText,
                        style = MaterialTheme.typography.labelMedium,
                        color = MeterLabelGray
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MeterDigitAmber,
                    letterSpacing = 1.2.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() }
                )
                if (trailingContent != null) {
                    trailingContent()
                } else if (trailingText != null) {
                    Text(
                        text = trailingText,
                        style = MaterialTheme.typography.labelMedium,
                        color = MeterLabelGray
                    )
                }
            }
        }
        content()
    }
}

@Composable
private fun AddSurchargeDialog(
    currency: String,
    onDismiss: () -> Unit,
    onConfirm: (
        name: String,
        type: SurchargeType,
        value: String,
        startTime: String,
        endTime: String,
        daysOfWeek: String
    ) -> Unit
) {
    var name by rememberSaveable { mutableStateOf("") }
    var type by rememberSaveable { mutableStateOf(SurchargeType.FIXED) }
    var value by rememberSaveable { mutableStateOf("") }
    var startTime by rememberSaveable { mutableStateOf("") }
    var endTime by rememberSaveable { mutableStateOf("") }
    var daysOfWeek by rememberSaveable { mutableStateOf("") }
    var attemptedSubmit by rememberSaveable { mutableStateOf(false) }

    val candidate = SurchargeDraft(
        localId = 0,
        name = name,
        type = type,
        value = value,
        startTime = startTime,
        endTime = endTime,
        daysOfWeek = daysOfWeek,
        isActive = true
    )
    val validationError = RateValidator.validateSurcharge(candidate)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MeterPanelBackground,
        titleContentColor = MeterLabelWhite,
        textContentColor = MeterPlaqueText,
        title = {
            Text(
                text = stringResource(R.string.rates_add_surcharge_dialog_title),
                style = MaterialTheme.typography.titleMedium
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(text = stringResource(R.string.rates_surcharge_name_label)) },
                    singleLine = true,
                    colors = rateFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )

                UnitTogglePair(
                    firstLabel = stringResource(R.string.rates_surcharge_type_fixed, currency),
                    firstSelected = type == SurchargeType.FIXED,
                    onFirstClick = { type = SurchargeType.FIXED },
                    secondLabel = stringResource(R.string.rates_surcharge_type_percent),
                    secondSelected = type == SurchargeType.PERCENTAGE,
                    onSecondClick = { type = SurchargeType.PERCENTAGE },
                    enabled = true
                )

                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    label = {
                        Text(
                            text = if (type == SurchargeType.FIXED) {
                                stringResource(R.string.rates_surcharge_amount_label, currency)
                            } else {
                                stringResource(R.string.rates_surcharge_percentage_label)
                            }
                        )
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.tabular(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = rateFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = startTime,
                    onValueChange = { startTime = it },
                    label = { Text(text = stringResource(R.string.rates_surcharge_start_time_label)) },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.rates_surcharge_start_time_placeholder),
                            color = MeterLabelGray
                        )
                    },
                    singleLine = true,
                    colors = rateFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = endTime,
                    onValueChange = { endTime = it },
                    label = { Text(text = stringResource(R.string.rates_surcharge_end_time_label)) },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.rates_surcharge_end_time_placeholder),
                            color = MeterLabelGray
                        )
                    },
                    singleLine = true,
                    colors = rateFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = daysOfWeek,
                    onValueChange = { daysOfWeek = it },
                    label = { Text(text = stringResource(R.string.rates_surcharge_days_label)) },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.rates_surcharge_days_placeholder),
                            color = MeterLabelGray
                        )
                    },
                    singleLine = true,
                    colors = rateFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )

                if (attemptedSubmit && validationError != null) {
                    Text(
                        text = validationError.toLocalizedMessage(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MeterForHireRed
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    attemptedSubmit = true
                    if (validationError == null) {
                        onConfirm(name, type, value, startTime, endTime, daysOfWeek)
                    }
                },
                modifier = Modifier.heightIn(min = 48.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MeterButtonTeal,
                    contentColor = MeterBackground
                )
            ) {
                Text(
                    text = stringResource(R.string.rates_add_surcharge_action),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
                colors = ButtonDefaults.textButtonColors(contentColor = MeterLabelWhite)
            ) {
                Text(
                    text = stringResource(R.string.rates_cancel_action),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    )
}

@Composable
private fun RateValidationError.toLocalizedMessage(): String = when (this) {
    is RateValidationError.FieldRequired -> {
        val fieldLabelRes = when (field) {
            RateField.BASE_FARE -> R.string.rates_validation_field_base_fare
            RateField.PER_DISTANCE_RATE -> R.string.rates_validation_field_distance_rate
            RateField.PER_MINUTE_WAIT -> R.string.rates_validation_field_wait_rate
            RateField.SPEED_THRESHOLD -> R.string.rates_validation_field_speed_threshold
            RateField.MINIMUM_FARE -> R.string.rates_validation_field_minimum_fare
            RateField.INCLUDED_INITIAL_DISTANCE -> R.string.rates_validation_field_included_distance
        }
        stringResource(R.string.rates_validation_required, stringResource(fieldLabelRes))
    }
    RateValidationError.CityNameRequired ->
        stringResource(R.string.rates_validation_city_name_required)
    RateValidationError.CurrencyRequired ->
        stringResource(R.string.rates_validation_currency_required)
    is RateValidationError.CurrencyTooLong ->
        pluralStringResource(R.plurals.rates_validation_currency_too_long, maxLength, maxLength)
    RateValidationError.SurchargeNameRequired ->
        stringResource(R.string.rates_validation_surcharge_name_required)
    is RateValidationError.SurchargeValueRequired -> {
        val labelRes = when (type) {
            SurchargeType.FIXED -> R.string.rates_validation_surcharge_amount
            SurchargeType.PERCENTAGE -> R.string.rates_validation_surcharge_percentage
        }
        stringResource(R.string.rates_validation_required, stringResource(labelRes))
    }
    RateValidationError.InvalidNumber ->
        stringResource(R.string.rates_validation_invalid_number)
    RateValidationError.NegativeNumber ->
        stringResource(R.string.rates_validation_non_negative)
    is RateValidationError.ExceedsMaximum ->
        stringResource(R.string.rates_validation_max_exceeded, maxFormatted)
    RateValidationError.IncompleteTimeWindow ->
        stringResource(R.string.rates_validation_time_window_incomplete)
    RateValidationError.InvalidTimeWindowFormat ->
        stringResource(R.string.rates_validation_time_window_format)
    RateValidationError.InvalidDaysOfWeek ->
        stringResource(R.string.rates_validation_days_of_week)
}

@Composable
private fun rateFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MeterButtonTeal,
    unfocusedBorderColor = MeterControlBorder,
    disabledBorderColor = MeterGlassBorderLight.copy(alpha = 0.5f),
    errorBorderColor = MeterForHireRed,
    focusedTextColor = MeterLabelWhite,
    unfocusedTextColor = MeterLabelWhite,
    disabledTextColor = MeterLabelGray,
    focusedLabelColor = MeterButtonTeal,
    unfocusedLabelColor = MeterPlaqueText,
    disabledLabelColor = MeterLabelGray,
    errorLabelColor = MeterForHireRed,
    cursorColor = MeterButtonTeal,
    focusedContainerColor = MeterGlassBackground,
    unfocusedContainerColor = MeterGlassBackground,
    disabledContainerColor = MeterBezelInner,
    errorContainerColor = MeterGlassBackground
)

private fun openUrlSafely(
    context: Context,
    url: String,
    onError: () -> Unit
) {
    openUrlSafely(
        url = url,
        launchUri = { trimmed ->
            context.startActivity(Intent(Intent.ACTION_VIEW, trimmed.toUri()))
        },
        onError = onError
    )
}

internal fun openUrlSafely(
    url: String,
    launchUri: (String) -> Unit,
    onError: () -> Unit
) {
    val trimmed = url.trim()
    if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) return
    try {
        launchUri(trimmed)
    } catch (_: ActivityNotFoundException) {
        onError()
    }
}
