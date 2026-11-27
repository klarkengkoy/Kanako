package com.smyddevstudio.kanako.ui.components

import android.icu.util.ULocale
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import com.smyddevstudio.kanako.R
import com.smyddevstudio.kanako.service.MascotSpeechBubbleShape
import com.smyddevstudio.kanako.ui.theme.KanakoTheme
import com.smyddevstudio.kanako.ui.theme.KanakoUiProfile
import java.util.Locale

private enum class InterfaceLanguage(
    val tag: String,
    val nativeName: String
) {
    ENGLISH("en", "English"),
    JAPANESE("ja", "日本語"),
    FRENCH("fr", "Français"),
    ITALIAN("it", "Italiano"),
    NEPALI("ne", "नेपाली"),
    FILIPINO("fil", "Filipino"),
    CHINESE_SIMPLIFIED("zh-Hans", "简体中文"),
    CHINESE_TRADITIONAL("zh-Hant", "繁體中文"),
    INDONESIAN("id", "Bahasa Indonesia"),
    KOREAN("ko", "한국어"),
    THAI("th", "ไทย"),
    VIETNAMESE("vi", "Tiếng Việt"),
    BURMESE("my", "မြန်မာ"),
    HINDI("hi", "हिन्दी");

    companion object {
        fun fromTag(tag: String): InterfaceLanguage? {
            val locale = Locale.forLanguageTag(tag)
            val languageTag = when (locale.language) {
                "tl" -> "fil"
                "in" -> "id"
                "zh" -> {
                    val script = ULocale.addLikelySubtags(ULocale.forLocale(locale)).script
                    "zh-$script"
                }
                else -> locale.language
            }
            return entries.firstOrNull { it.tag == languageTag }
        }
    }
}

@Composable
internal fun HomeLanguagePicker(
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val configuration = LocalConfiguration.current
    val selectedTag = AppCompatDelegate.getApplicationLocales().get(0)?.toLanguageTag()
    val displayLanguage = LocaleListCompat.wrap(configuration.locales).interfaceLanguage()
    LanguagePickerContent(
        selectedLanguageTag = selectedTag,
        displayLanguageTag = displayLanguage.tag,
        onLanguageSelected = { tag ->
            val locales = LocaleListCompat.forLanguageTags(tag)
            if (locales != AppCompatDelegate.getApplicationLocales()) {
                AppCompatDelegate.setApplicationLocales(locales)
            }
        },
        modifier = modifier,
        enabled = enabled
    )
}

private fun LocaleListCompat.interfaceLanguage(): InterfaceLanguage =
    (0 until size()).firstNotNullOfOrNull { index ->
        get(index)?.toLanguageTag()?.let(InterfaceLanguage::fromTag)
    } ?: InterfaceLanguage.ENGLISH

@Composable
internal fun LanguagePickerContent(
    selectedLanguageTag: String?,
    displayLanguageTag: String,
    onLanguageSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    var expanded by remember { mutableStateOf(false) }
    val displayLanguage = InterfaceLanguage.fromTag(displayLanguageTag) ?: InterfaceLanguage.ENGLISH
    val selectedLanguage = selectedLanguageTag?.let(InterfaceLanguage::fromTag) ?: displayLanguage
    var menuWidth by remember { mutableIntStateOf(0) }
    val pointerInset = with(LocalDensity.current) { 24.dp.toPx() }
    val menuShape = remember(menuWidth, pointerInset) {
        MascotSpeechBubbleShape(
            aboveMascot = false,
            tipFraction = if (menuWidth > 0) 1f - (pointerInset / menuWidth) else 0.9f
        )
    }
    val description = stringResource(R.string.language_button, displayLanguage.nativeName)
    val menuState = stringResource(
        if (expanded) R.string.language_menu_expanded else R.string.language_menu_collapsed
    )
    LaunchedEffect(enabled) {
        if (!enabled) expanded = false
    }
    Box(modifier) {
        KanakoIconButton(
            onClick = { expanded = !expanded },
            enabled = enabled,
            modifier = Modifier.size(48.dp)
                .background(MaterialTheme.colorScheme.surface, CircleShape)
                .semantics {
                    contentDescription = description
                    stateDescription = menuState
                }
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_language_globe),
                contentDescription = null,
                modifier = Modifier.size(24.dp)
            )
        }
        DropdownMenu(
            expanded = expanded && enabled,
            onDismissRequest = { expanded = false },
            modifier = Modifier.widthIn(min = 224.dp, max = 320.dp)
                .onSizeChanged { menuWidth = it.width }
                .border(1.dp, MaterialTheme.colorScheme.primaryContainer, menuShape),
            shape = menuShape,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 3.dp,
            shadowElevation = 8.dp
        ) {
            InterfaceLanguage.entries.forEach { language ->
                LanguageMenuItem(
                    language = language,
                    isSelected = selectedLanguage == language,
                    onClick = {
                        expanded = false
                        onLanguageSelected(language.tag)
                    }
                )
            }
        }
    }
}

@Composable
private fun LanguageMenuItem(
    language: InterfaceLanguage,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    DropdownMenuItem(
        text = {
            Text(
                language.nativeName,
                style = MaterialTheme.typography.bodyLarge,
                color = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer
                    else MaterialTheme.colorScheme.onSurface
            )
        },
        onClick = onClick,
        modifier = modifier.padding(horizontal = 8.dp)
            .clip(KanakoUiProfile.choiceShape)
            .background(if (isSelected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .heightIn(min = 48.dp)
            .semantics { selected = isSelected },
        trailingIcon = {
            if (isSelected) {
                Icon(
                    Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        },
        contentPadding = PaddingValues(horizontal = 12.dp)
    )
}

@Preview(showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HomeLanguagePickerPreview() {
    KanakoTheme {
        Surface {
            LanguagePickerContent("ja", "ja", {}, Modifier.padding(16.dp))
        }
    }
}

@Preview(showBackground = true)
@Preview(name = "Dark menu", showBackground = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Large text menu", showBackground = true, fontScale = 2f)
@Composable
private fun LanguageMenuPreview() {
    KanakoTheme {
        Surface(
            shape = MascotSpeechBubbleShape(false, 0.9f),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primaryContainer)
        ) {
            Column(Modifier.widthIn(max = 320.dp).padding(vertical = 8.dp)) {
                InterfaceLanguage.entries.forEach { language ->
                    LanguageMenuItem(language, language == InterfaceLanguage.CHINESE_TRADITIONAL, {})
                }
            }
        }
    }
}
