package com.happypuppy.taximeter.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.happypuppy.taximeter.R
import com.happypuppy.taximeter.domain.models.CityRate
import com.happypuppy.taximeter.domain.models.DistanceUnit
import com.happypuppy.taximeter.ui.theme.MeterButtonTeal
import com.happypuppy.taximeter.ui.theme.MeterControlBorder
import com.happypuppy.taximeter.ui.theme.MeterDigitAmber
import com.happypuppy.taximeter.ui.theme.MeterGlassBackground
import com.happypuppy.taximeter.ui.theme.MeterHiredGreen
import com.happypuppy.taximeter.ui.theme.MeterLabelGray
import com.happypuppy.taximeter.ui.theme.MeterLabelWhite
import com.happypuppy.taximeter.ui.theme.MeterPanelBackground
import com.happypuppy.taximeter.ui.theme.isLargeFontScale
import com.happypuppy.taximeter.utils.NearestCitySelector
import com.happypuppy.taximeter.utils.TripSummaryFormatter
import com.happypuppy.taximeter.utils.UnitConversions
import java.text.NumberFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CityPickerSheet(
    availableCities: List<CityRate>,
    activeCityId: Int?,
    nearestCityId: Int?,
    cityDistancesMeters: Map<Int, Double>,
    isTripLocked: Boolean,
    onCitySelected: (Int) -> Unit,
    onEditCityRates: (Int) -> Unit,
    onDismiss: () -> Unit,
    onAddCustomCity: () -> Unit = {}
) {
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    )
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MeterPanelBackground,
        contentColor = MeterLabelWhite
    ) {
        CityPickerContent(
            availableCities = availableCities,
            activeCityId = activeCityId,
            nearestCityId = nearestCityId,
            cityDistancesMeters = cityDistancesMeters,
            isTripLocked = isTripLocked,
            onCitySelected = onCitySelected,
            onEditCityRates = onEditCityRates,
            onAddCustomCity = onAddCustomCity,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )
    }
}

/**
 * Stateless searchable city picker body (directly testable in Compose UI tests).
 * Pins [nearestCityId] on top when known and filters by city name or country code.
 */
@Composable
fun CityPickerContent(
    availableCities: List<CityRate>,
    activeCityId: Int?,
    nearestCityId: Int?,
    cityDistancesMeters: Map<Int, Double>,
    isTripLocked: Boolean,
    onCitySelected: (Int) -> Unit,
    onEditCityRates: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onAddCustomCity: () -> Unit = {}
) {
    var query by rememberSaveable { mutableStateOf("") }

    val orderedCities = remember(availableCities, nearestCityId, cityDistancesMeters) {
        NearestCitySelector.orderCitiesForPicker(
            cities = availableCities,
            nearestCityId = nearestCityId,
            distancesMeters = cityDistancesMeters
        )
    }

    val filteredCities = remember(orderedCities, query) {
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) {
            orderedCities
        } else {
            orderedCities.filter { city ->
                city.cityName.lowercase().contains(needle) ||
                    city.countryCode.lowercase().contains(needle)
            }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = stringResource(R.string.city_picker_title),
            color = MeterLabelWhite,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics { heading() }
        )

        if (isTripLocked) {
            Text(
                text = stringResource(R.string.city_picker_locked_notice),
                color = MeterDigitAmber,
                style = MaterialTheme.typography.bodySmall
            )
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            placeholder = {
                Text(
                    text = stringResource(R.string.city_picker_search_placeholder),
                    color = MeterLabelGray
                )
            },
            leadingIcon = {
                Icon(
                    painter = painterResource(R.drawable.ic_search),
                    contentDescription = null,
                    tint = MeterLabelGray
                )
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = MeterLabelWhite,
                unfocusedTextColor = MeterLabelWhite,
                focusedBorderColor = MeterButtonTeal,
                unfocusedBorderColor = MeterControlBorder,
                focusedContainerColor = MeterGlassBackground,
                unfocusedContainerColor = MeterGlassBackground,
                cursorColor = MeterButtonTeal
            ),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth()
        )

        if (filteredCities.isEmpty()) {
            Text(
                text = stringResource(R.string.city_picker_empty_results),
                color = MeterLabelGray,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(vertical = 24.dp)
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(filteredCities, key = { it.id }) { city ->
                    CityPickerRow(
                        city = city,
                        isSelected = city.id == activeCityId,
                        isNearest = city.id == nearestCityId,
                        distanceMeters = cityDistancesMeters[city.id],
                        isTripLocked = isTripLocked,
                        onSelect = { onCitySelected(city.id) },
                        onEdit = { onEditCityRates(city.id) }
                    )
                }
            }
        }

        OutlinedButton(
            onClick = onAddCustomCity,
            enabled = !isTripLocked,
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(
                width = 1.dp,
                color = if (!isTripLocked) MeterButtonTeal else MeterControlBorder
            ),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = MeterButtonTeal,
                disabledContentColor = MeterLabelGray
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_add),
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.size(ButtonDefaults.IconSpacing))
            Text(
                text = stringResource(R.string.city_picker_add_custom_action),
                style = MaterialTheme.typography.labelLarge
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun CityPickerRow(
    city: CityRate,
    isSelected: Boolean,
    isNearest: Boolean,
    distanceMeters: Double?,
    isTripLocked: Boolean,
    onSelect: () -> Unit,
    onEdit: () -> Unit
) {
    val borderColor = if (isSelected) MeterButtonTeal else MeterControlBorder
    val backgroundColor = if (isSelected) MeterButtonTeal.copy(alpha = 0.14f) else MeterGlassBackground
    val isLargeFont = isLargeFontScale()
    val cityTitle = if (city.countryCode.isBlank()) {
        city.cityName
    } else {
        stringResource(
            R.string.city_picker_name_country_format,
            city.cityName,
            city.countryCode
        )
    }
    val rateSummary = rememberLocalizedRateSummary(city, distanceMeters)
    val rowModifier = Modifier
        .fillMaxWidth()
        .background(backgroundColor, RoundedCornerShape(8.dp))
        .border(1.dp, borderColor, RoundedCornerShape(8.dp))
        .clickable(enabled = !isTripLocked, role = Role.Button, onClick = onSelect)
        .padding(horizontal = 12.dp, vertical = 10.dp)

    if (isLargeFont) {
        Column(
            modifier = rowModifier,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = cityTitle,
                color = MeterLabelWhite,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (isNearest || city.isUserEdited) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (isNearest) {
                        CityStatusChip(
                            label = stringResource(R.string.city_picker_nearest_badge),
                            color = MeterHiredGreen
                        )
                    }
                    if (city.isUserEdited) {
                        CityStatusChip(
                            label = stringResource(R.string.city_picker_edited_badge),
                            color = MeterDigitAmber
                        )
                    }
                }
            }
            Text(
                text = rateSummary,
                color = MeterLabelGray,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_tune),
                        contentDescription = stringResource(
                            R.string.city_picker_edit_rates_cd,
                            city.cityName
                        ),
                        tint = MeterButtonTeal
                    )
                }
            }
        }
    } else {
        Row(
            modifier = rowModifier,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = cityTitle,
                        color = MeterLabelWhite,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isNearest) {
                        CityStatusChip(
                            label = stringResource(R.string.city_picker_nearest_badge),
                            color = MeterHiredGreen
                        )
                    }
                    if (city.isUserEdited) {
                        CityStatusChip(
                            label = stringResource(R.string.city_picker_edited_badge),
                            color = MeterDigitAmber
                        )
                    }
                }
                Text(
                    text = rateSummary,
                    color = MeterLabelGray,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = onEdit,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_tune),
                    contentDescription = stringResource(
                        R.string.city_picker_edit_rates_cd,
                        city.cityName
                    ),
                    tint = MeterButtonTeal
                )
            }
        }
    }
    HorizontalDivider(color = Color.Transparent, thickness = 0.dp)
}

@Composable
internal fun CityStatusChip(
    label: String,
    color: Color
) {
    Text(
        text = label,
        color = color,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .background(color.copy(alpha = 0.14f), RoundedCornerShape(4.dp))
            .border(1.dp, color.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    )
}

@Composable
private fun rememberLocalizedRateSummary(
    city: CityRate,
    distanceMeters: Double?
): String {
    val locale = LocalLocale.current.platformLocale
    val baseAmount = TripSummaryFormatter.formatCurrencyAmount(city.baseFare, city.currency, locale)
    val unitRate = when (city.distanceUnit) {
        DistanceUnit.MILE -> stringResource(
            R.string.city_picker_rate_per_mile,
            TripSummaryFormatter.formatCurrencyAmount(city.perMileRate, city.currency, locale)
        )
        DistanceUnit.KM -> stringResource(
            R.string.city_picker_rate_per_km,
            TripSummaryFormatter.formatCurrencyAmount(city.perKmRate, city.currency, locale)
        )
    }
    val baseSummary = stringResource(R.string.city_picker_rate_summary, baseAmount, unitRate)
    if (distanceMeters == null) return baseSummary
    val distanceNumber = formatDistanceAwayNumber(city.distanceUnit, distanceMeters, locale)
    val distanceText = when (city.distanceUnit) {
        DistanceUnit.MILE -> stringResource(R.string.city_picker_distance_miles_away, distanceNumber)
        DistanceUnit.KM -> stringResource(R.string.city_picker_distance_km_away, distanceNumber)
    }
    return stringResource(R.string.city_picker_rate_summary_with_distance, baseSummary, distanceText)
}

internal fun formatDistanceAwayNumber(
    distanceUnit: DistanceUnit,
    distanceMeters: Double,
    locale: Locale = Locale.getDefault()
): String {
    val value = when (distanceUnit) {
        DistanceUnit.MILE -> UnitConversions.metersToMiles(distanceMeters)
        DistanceUnit.KM -> distanceMeters / 1000.0
    }
    val formatter = NumberFormat.getNumberInstance(locale).apply {
        minimumFractionDigits = 1
        maximumFractionDigits = 1
    }
    return formatter.format(value)
}

internal fun formatRateSummary(
    city: CityRate,
    distanceMeters: Double?,
    locale: Locale = Locale.getDefault()
): String {
    val unitRate = when (city.distanceUnit) {
        DistanceUnit.MILE -> "${TripSummaryFormatter.formatCurrencyAmount(city.perMileRate, city.currency, locale)}/mi"
        DistanceUnit.KM -> "${TripSummaryFormatter.formatCurrencyAmount(city.perKmRate, city.currency, locale)}/km"
    }
    val base = "${TripSummaryFormatter.formatCurrencyAmount(city.baseFare, city.currency, locale)} base + $unitRate"
    if (distanceMeters == null) return base
    val distanceNumber = formatDistanceAwayNumber(city.distanceUnit, distanceMeters, locale)
    val distanceText = when (city.distanceUnit) {
        DistanceUnit.MILE -> "$distanceNumber mi away"
        DistanceUnit.KM -> "$distanceNumber km away"
    }
    return "$base - $distanceText"
}
