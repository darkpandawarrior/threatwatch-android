package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.darkpandawarrior.threatwatch.core.model.FilterField

/** The words for a filter field. Exhaustive: a tenth field will not compile until it is named here. */
@Composable
fun FilterField.label(): String =
    stringResource(
        when (this) {
            FilterField.Categories -> R.string.subs_field_categories
            FilterField.Actors -> R.string.subs_field_actors
            FilterField.RansomwareFamilies -> R.string.subs_field_ransomware
            FilterField.Products -> R.string.subs_field_products
            FilterField.Vendors -> R.string.subs_field_vendors
            FilterField.Tools -> R.string.subs_field_tools
            FilterField.Techniques -> R.string.subs_field_techniques
            FilterField.TargetSectors -> R.string.subs_field_sectors
            FilterField.TargetCountries -> R.string.subs_field_countries
        },
    )
