package com.oncheck.app.ui.screens.family

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import coil3.compose.AsyncImage
import com.oncheck.app.R
import java.io.File

@Composable
fun FamilyPhoto(
    model: Any?,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    if (model == null) {
        Box(
            modifier =
                modifier
                    .size(size)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.Person,
                contentDescription = stringResource(R.string.family_photo_missing),
                modifier = Modifier.size(size / 2),
            )
        }
    } else {
        AsyncImage(
            model = model,
            contentDescription = stringResource(R.string.family_photo_description),
            modifier = modifier.size(size).clip(CircleShape),
            contentScale = ContentScale.Crop,
        )
    }
}

internal fun familyPhotoFile(path: String?): File? = path?.let(::File)
