package com.smyddevstudio.kanako.ui.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable
import com.smyddevstudio.kanako.model.TutorialPath

@Suppress("DEPRECATION")
sealed interface Screen : NavKey {
    @Serializable
    data object Home : Screen

    @Serializable
    data object HowItWorks : Screen

    @Serializable
    data class Help(val topic: HelpTopic) : Screen

    @Deprecated("Restored legacy stacks return to Home")
    @Serializable
    data class Tutorial(val path: TutorialPath? = null) : Screen

    @Serializable
    data object Camera : Screen

    @Serializable
    data object CameraResult : Screen

    @Serializable
    data object Gallery : Screen

    @Serializable
    data class SavedImage(val uri: String, val name: String) : Screen

    @Deprecated("Restored legacy stacks return to Home")
    @Serializable
    data object SetupPermissions : Screen

    @Serializable
    data object Preferences : Screen

    @Serializable
    data object Account : Screen
}

@Serializable
enum class HelpTopic { FLOATING_READER, CAMERA, APPEARANCE, PRIVACY, TROUBLESHOOTING }
