package com.example.data.parser

import com.example.domain.model.MovesetCategory

/**
 * Classifies extracted XFBIN moveset identifiers/functions into readable categories.
 * Unrecognized identifiers are preserved as [MovesetCategory.UNKNOWN].
 */
object MovesetDetector {

    private data class PatternRule(
        val category: MovesetCategory,
        val keywords: List<Regex>,
    )

    private val RULES: List<PatternRule> = listOf(
        PatternRule(
            category = MovesetCategory.COMBO_1,
            keywords = listOf(
                Regex("""(?:^|[_\-.])(cmb|combo|atk_c|nml_atk)[_\-]?0?1(?:$|[_\-.])"""),
                Regex("""(?:^|[_\-.])c1(?:_atk|_cmb|_mot|_hit)?(?:$|[_\-.])"""),
                Regex("""combo_?up|ground_?combo_?1"""),
            ),
        ),
        PatternRule(
            category = MovesetCategory.COMBO_2,
            keywords = listOf(
                Regex("""(?:^|[_\-.])(cmb|combo|atk_c|nml_atk)[_\-]?0?2(?:$|[_\-.])"""),
                Regex("""(?:^|[_\-.])c2(?:_atk|_cmb|_mot|_hit)?(?:$|[_\-.])"""),
                Regex("""combo_?down|ground_?combo_?2"""),
            ),
        ),
        PatternRule(
            category = MovesetCategory.COMBO_3,
            keywords = listOf(
                Regex("""(?:^|[_\-.])(cmb|combo|atk_c|nml_atk)[_\-]?0?3(?:$|[_\-.])"""),
                Regex("""(?:^|[_\-.])c3(?:_atk|_cmb|_mot|_hit)?(?:$|[_\-.])"""),
                Regex("""combo_?neutral|ground_?combo_?3"""),
            ),
        ),
        PatternRule(
            category = MovesetCategory.AIR_COMBO,
            keywords = listOf(
                Regex("""air[_\-]?(cmb|combo|atk|hit|mot)"""),
                Regex("""jump[_\-]?(cmb|combo|atk)"""),
                Regex("""(?:^|[_\-.])j_?atk(?:$|[_\-.0-9])"""),
                Regex("""aerial"""),
            ),
        ),
        PatternRule(
            category = MovesetCategory.THROW,
            keywords = listOf(
                Regex("""(?:^|[_\-.])(throw|thw|grab|grb|nage)(?:$|[_\-.0-9])"""),
                Regex("""throw_?atk|grb_?mot"""),
            ),
        ),
        PatternRule(
            category = MovesetCategory.NINJUTSU_1,
            keywords = listOf(
                Regex("""(?:^|[_\-.])(nnt|nin|ninjutsu|jutsu|skl|skill|sp)[_\-]?0?1(?:$|[_\-.])"""),
                Regex("""skill_?a(?:$|[_\-.])"""),
            ),
        ),
        PatternRule(
            category = MovesetCategory.NINJUTSU_2,
            keywords = listOf(
                Regex("""(?:^|[_\-.])(nnt|nin|ninjutsu|jutsu|skl|skill|sp)[_\-]?0?2(?:$|[_\-.])"""),
                Regex("""skill_?b(?:$|[_\-.])"""),
            ),
        ),
        PatternRule(
            category = MovesetCategory.ULTIMATE_JUTSU,
            keywords = listOf(
                Regex("""(?:^|[_\-.])(ougi|ugi|ult|ultimate|sp_atk|team_ougi|finisher)(?:$|[_\-.0-9])"""),
                Regex("""ougi_?mot|ult_?jutsu|secret_?tech"""),
            ),
        ),
        PatternRule(
            category = MovesetCategory.AWAKENING,
            keywords = listOf(
                Regex("""(?:^|[_\-.])(awk|awake|awakening|kakusei|sp_mode)(?:$|[_\-.0-9])"""),
                Regex("""awk_?act|awk_?mot|awk_?prm"""),
            ),
        ),
        PatternRule(
            category = MovesetCategory.LEADER_SWITCH,
            keywords = listOf(
                Regex("""(?:^|[_\-.])(ldr|leader|l_chg|switch|swap|m_sw|support_chg)(?:$|[_\-.0-9])"""),
                Regex("""leader_?switch|char_?change|tag_?atk"""),
            ),
        ),
    )

    // Broad filter indicating a token likely belongs to moveset / combat parameter definitions
    private val MOVESET_SIGNAL_REGEX = Regex(
        """(cmb|combo|atk|mot|act|prm|skl|skill|nnt|nin|jutsu|ougi|ugi|ult|awk|awake|throw|thw|grb|grab|ldr|switch|swap|chg|hit|sp_|air_|jump_|fnc|func|ref_)""",
        RegexOption.IGNORE_CASE,
    )

    fun classify(identifier: String): MovesetCategory {
        val lower = identifier.lowercase()
        for (rule in RULES) {
            if (rule.keywords.any { it.containsMatchIn(lower) }) {
                return rule.category
            }
        }
        return MovesetCategory.UNKNOWN
    }

    fun looksLikeMovesetToken(identifier: String): Boolean {
        if (identifier.length < 3) return false
        val lower = identifier.lowercase()
        // Exclude pure file extensions or generic engine chunk boilerplate
        if (lower in IGNORED_BOILERPLATE) return false
        if (lower.startsWith("nuccchunk")) return false
        if (lower.endsWith(".dds") || lower.endsWith(".png") || lower.endsWith(".wav") || lower.endsWith(".acb")) return false
        return MOVESET_SIGNAL_REGEX.containsMatchIn(lower)
    }

    fun buildDisplayName(category: MovesetCategory, internalName: String): String {
        return if (category == MovesetCategory.UNKNOWN) {
            "Unknown Moveset"
        } else {
            category.displayLabel
        }
    }

    private val IGNORED_BOILERPLATE = setOf(
        "nucc",
        "true",
        "false",
        "none",
        "null",
        "data",
        "spc",
    )
}
