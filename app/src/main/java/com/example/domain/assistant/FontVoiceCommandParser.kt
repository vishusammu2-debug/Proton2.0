package com.example.domain.assistant

import com.example.ui.theme.ProtonFontPreset
import com.example.ui.theme.ProtonFontWeightMode

sealed class FontVoiceCommand {
    data object OpenOrListFonts : FontVoiceCommand()
    data class SetPreset(val preset: ProtonFontPreset) : FontVoiceCommand()
    data class AdjustTextScale(val delta: Float) : FontVoiceCommand()
    data object RestoreDefaults : FontVoiceCommand()
    data class SetWeightMode(val mode: ProtonFontWeightMode) : FontVoiceCommand()
}

object FontVoiceCommandParser {

    fun parse(rawInput: String): FontVoiceCommand? {
        val text = rawInput.trim().lowercase()
            .removePrefix("hey proton")
            .removePrefix("ok proton")
            .trim(' ', ',', '.', '!', '?')

        if (text.isBlank()) return null

        // Restore defaults
        if ((text.contains("restore") || text.contains("reset")) && text.contains("font")) {
            return FontVoiceCommand.RestoreDefaults
        }

        // Increase / decrease text size
        if ((text.contains("bigger") || text.contains("larger") || text.contains("increase")) &&
            (text.contains("text") || text.contains("font") || text.contains("size"))
        ) {
            return FontVoiceCommand.AdjustTextScale(+0.08f)
        }
        if ((text.contains("smaller") || text.contains("reduce") || text.contains("decrease")) &&
            (text.contains("text") || text.contains("font") || text.contains("size"))
        ) {
            return FontVoiceCommand.AdjustTextScale(-0.08f)
        }

        // Direct font family switches
        if (text.contains("orbitron")) return FontVoiceCommand.SetPreset(ProtonFontPreset.ORBITRON)
        if (text.contains("manrope")) return FontVoiceCommand.SetPreset(ProtonFontPreset.MANROPE)
        if (text.contains("inter font") || text == "use inter" || text.contains("to inter")) {
            return FontVoiceCommand.SetPreset(ProtonFontPreset.INTER)
        }
        if (text.contains("roboto")) return FontVoiceCommand.SetPreset(ProtonFontPreset.ROBOTO)
        if (text.contains("jetbrains") || text.contains("mono font") || text.contains("monospace")) {
            return FontVoiceCommand.SetPreset(ProtonFontPreset.JETBRAINS_MONO)
        }
        if (text.contains("mixed luxury") || text.contains("default font")) {
            return FontVoiceCommand.SetPreset(ProtonFontPreset.MIXED_LUXURY)
        }

        // Weight switches
        if (text.contains("font") && text.contains("bold") && !text.contains("semibold")) {
            return FontVoiceCommand.SetWeightMode(ProtonFontWeightMode.BOLD)
        }
        if (text.contains("font") && text.contains("semibold")) {
            return FontVoiceCommand.SetWeightMode(ProtonFontWeightMode.SEMIBOLD)
        }

        // Generic "change font" / "show fonts"
        if (text.contains("change font") || text.contains("switch font") ||
            text.contains("available font") || text.contains("font settings")
        ) {
            return FontVoiceCommand.OpenOrListFonts
        }

        return null
    }
}
