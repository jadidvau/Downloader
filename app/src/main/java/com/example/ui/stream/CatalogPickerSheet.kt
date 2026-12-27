package com.example.ui.stream

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.stream.CatalogOption

private val GROUP_ORDER = listOf(
    "Installed Addons",
    "Core",
    "IMDb",
    "OTT Discovery",
    "Regional & Bangla",
    "Genres & Seasonal"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogPickerSheet(
    options: List<CatalogOption>,
    selectedOption: CatalogOption,
    onSelect: (CatalogOption) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var filterQuery by remember { mutableStateOf("") }

    val grouped = remember(options, filterQuery) {
        val q = filterQuery.trim()
        val filtered = if (q.isEmpty()) {
            options
        } else {
            options.filter {
                it.label.contains(q, ignoreCase = true) ||
                    it.group.contains(q, ignoreCase = true)
            }
        }
        val map = filtered.groupBy { it.group }
        GROUP_ORDER.mapNotNull { groupName ->
            map[groupName]?.takeIf { it.isNotEmpty() }?.let { groupName to it }
        } + map.entries
            .filter { it.key !in GROUP_ORDER }
            .map { it.key to it.value }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StreamColors.Card,
        contentColor = StreamColors.TextPrimary,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp)
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Choose Catalog",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = StreamColors.TextPrimary
                    )
                    Text(
                        text = "${options.size} catalogs from built-in & installed addons",
                        style = MaterialTheme.typography.labelSmall,
                        color = StreamColors.TextSecondary
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("catalog_picker_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cd_close_dialog),
                        tint = StreamColors.TextSecondary
                    )
                }
            }

            OutlinedTextField(
                value = filterQuery,
                onValueChange = { filterQuery = it },
                placeholder = {
                    Text(
                        text = "Filter categories (e.g. Bengali, Netflix, IMDb)...",
                        color = StreamColors.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = StreamColors.TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                },
                trailingIcon = {
                    if (filterQuery.isNotEmpty()) {
                        IconButton(onClick = { filterQuery = "" }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.cd_clear_url),
                                tint = StreamColors.TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = StreamColors.Surface,
                    unfocusedContainerColor = StreamColors.Surface,
                    focusedBorderColor = StreamColors.Crimson,
                    unfocusedBorderColor = StreamColors.HairlineBorder,
                    focusedTextColor = StreamColors.TextPrimary,
                    unfocusedTextColor = StreamColors.TextPrimary,
                    cursorColor = StreamColors.Crimson
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp)
                    .testTag("catalog_picker_filter_input")
            )

            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                grouped.forEach { (groupName, groupItems) ->
                    item(key = "hdr_$groupName") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 6.dp, top = 12.dp, bottom = 6.dp)
                        ) {
                            if (groupName == "Installed Addons") {
                                Icon(
                                    imageVector = Icons.Rounded.Extension,
                                    contentDescription = null,
                                    tint = StreamColors.Crimson,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text(
                                text = groupName.uppercase(),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp,
                                    fontSize = 10.5.sp
                                ),
                                color = if (groupName == "Installed Addons") StreamColors.Crimson else StreamColors.TextMuted
                            )
                        }
                    }
                    items(groupItems, key = { it.id }) { option ->
                        val isSelected = option.id == selectedOption.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isSelected) StreamColors.Crimson.copy(alpha = 0.16f)
                                    else StreamColors.Surface.copy(alpha = 0.45f)
                                )
                                .border(
                                    width = if (isSelected) 1.dp else 0.dp,
                                    color = if (isSelected) StreamColors.Crimson.copy(alpha = 0.55f) else StreamColors.HairlineBorder,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable {
                                    onSelect(option)
                                    onDismiss()
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                                .testTag("catalog_option_${option.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = option.label,
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (isSelected) StreamColors.TextPrimary else StreamColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (option.isDynamicAddonCatalog) {
                                    Text(
                                        text = "Dynamic catalog • ${option.mediaType}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = StreamColors.TextMuted
                                    )
                                }
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = StreamColors.Crimson,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                    item(key = "div_$groupName") {
                        Spacer(modifier = Modifier.height(4.dp))
                        HorizontalDivider(color = StreamColors.HairlineBorder.copy(alpha = 0.5f))
                    }
                }
                item(key = "picker_bottom_pad") {
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}
