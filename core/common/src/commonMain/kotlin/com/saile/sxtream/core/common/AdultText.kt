package com.saile.sxtream.core.common

import java.text.Normalizer

private val COMBINING_MARKS = Regex("""\p{InCombiningDiacriticalMarks}+""")

// Palavras inteiras (sem \b, que falha ao lado de "+" e no meio de "erótico").
// Sem "sex"/"sexo" soltos: marcariam "Sex Education". "Adult Swim" é desenho.
private val ADULT_WORDS = Regex(
    """(?<![\p{L}\p{N}])(?:adult(?!\s*swim)(?:[oa]s?|s)?|xxx|porn\w*|erotic\w*|onlyfans|playboy|sexy\s*hot|hentai|brazzers|hustler|penthouse)(?![\p{L}\p{N}])""",
)
private val ADULT_AGE = Regex("""(?<!\p{N})(?:\+\s?18|18\s?\+)(?!\p{N})""")

/** Texto sem acentos e em minúsculas, para comparar nomes de painéis. */
fun foldAccents(text: String): String =
    COMBINING_MARKS.replace(Normalizer.normalize(text, Normalizer.Form.NFD), "").lowercase()

/** Regra única de conteúdo adulto pelo nome (categoria, canal, filme ou série). */
fun looksAdult(text: String): Boolean {
    val folded = foldAccents(text)
    return ADULT_WORDS.containsMatchIn(folded) || ADULT_AGE.containsMatchIn(folded)
}
