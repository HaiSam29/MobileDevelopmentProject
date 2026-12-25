package com.example.mobiledevelopmentproject.ui.customer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.mobiledevelopmentproject.R
import com.example.mobiledevelopmentproject.data.model.StoreCategory
import com.example.mobiledevelopmentproject.ui.theme.MobileDevelopmentProjectTheme

// K6 categorie (Mohamed): de rij met chips onder de slider op Ontdekken. Eén keuze tegelijk.
// selected = null betekent "Alle". De keuze zelf zit in de ViewModel, niet hier.
@Composable
fun CategoryFilter(
    selected: StoreCategory?,
    onSelect: (StoreCategory?) -> Unit,
    modifier: Modifier = Modifier
) {
    // LazyRow: de chips passen niet naast elkaar op een smal scherm, dus de rij scrolt opzij.
    LazyRow(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        // contentPadding i.p.v. padding: 16.dp opzij zoals de slider, maar de chips
        // scrollen wel door tot aan de rand van het scherm.
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            CategoryChip(
                label = stringResource(R.string.category_filter_all),
                selected = selected == null,
                onClick = { onSelect(null) }
            )
        }
        // Eén chip per waarde van de enum: een nieuwe categorie verschijnt hier vanzelf.
        items(StoreCategory.entries) { category ->
            CategoryChip(
                label = stringResource(category.label),
                selected = selected == category,
                onClick = { onSelect(category) }
            )
        }
    }
}

// K6 categorie (Mohamed): één chip. De kleuren komen uit het thema.
// FilterChip meldt zelf aan TalkBack of hij geselecteerd is, extra semantics is niet nodig.
@Composable
private fun CategoryChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(text = label) },
        // Het vinkje enkel bij de gekozen chip: zo hangt de keuze niet alleen van de kleur af.
        leadingIcon = if (selected) {
            {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    // null: TalkBack zegt al "geselecteerd".
                    contentDescription = null,
                    modifier = Modifier.size(FilterChipDefaults.IconSize)
                )
            }
        } else {
            null
        }
    )
}

// K6 categorie (Mohamed): "Bakker" geselecteerd.
@Preview(showBackground = true)
@Composable
private fun CategoryFilterPreview() {
    MobileDevelopmentProjectTheme {
        CategoryFilter(selected = StoreCategory.BAKERY, onSelect = {})
    }
}
