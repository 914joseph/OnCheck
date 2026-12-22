package com.oncheck.app.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.oncheck.app.R

enum class TopTab(
    val route: Any,
    @StringRes val labelRes: Int,
    val icon: ImageVector,
) {
    Home(HomeRoute, R.string.tab_expenses, Icons.AutoMirrored.Filled.ReceiptLong),
    Family(FamilyRoute, R.string.tab_family, Icons.Filled.Groups),
    Profile(ProfileRoute, R.string.tab_profile, Icons.Filled.Person),
}

@Composable
fun OnCheckBottomBar(
    selected: TopTab,
    onSelect: (TopTab) -> Unit,
    pendingCount: Int = 0,
    modifier: Modifier = Modifier,
) {
    NavigationBar(modifier = modifier) {
        TopTab.entries.forEach { tab ->
            val description =
                if (tab == TopTab.Family && pendingCount > 0) {
                    pluralStringResource(R.plurals.family_tab_pending_description, pendingCount, pendingCount)
                } else {
                    stringResource(tab.labelRes)
                }
            NavigationBarItem(
                selected = tab == selected,
                onClick = { onSelect(tab) },
                modifier = Modifier.semantics { contentDescription = description },
                icon = {
                    if (tab == TopTab.Family && pendingCount > 0) {
                        BadgedBox(badge = { Badge { Text(pendingCount.toString()) } }) {
                            Icon(tab.icon, contentDescription = null)
                        }
                    } else {
                        Icon(tab.icon, contentDescription = null)
                    }
                },
                label = { Text(stringResource(tab.labelRes)) },
            )
        }
    }
}
