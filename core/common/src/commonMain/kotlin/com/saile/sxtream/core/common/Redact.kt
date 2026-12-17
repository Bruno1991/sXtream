package com.saile.sxtream.core.common

private val QUERY_SECRET = Regex("""(?<![a-zA-Z0-9_])((?:username|password|user|pass|token|t)=)[^&\s#"']*""", RegexOption.IGNORE_CASE)
private val STREAM_PATH = Regex("""/(live|movie|series|timeshift)/[^/\s]+/[^/\s]+/""", RegexOption.IGNORE_CASE)
private val BASIC_AUTH = Regex("""//[^/@\s:]+:[^/@\s]+@""")

/** Remove usuário, senha e tokens de qualquer texto antes de exibir em erro ou registrar em log. */
fun redact(text: String, vararg secrets: String): String {
    var out = text
        .replace(QUERY_SECRET, "$1***")
        .replace(STREAM_PATH, "/$1/***/***/")
        .replace(BASIC_AUTH, "//***:***@")
    for (secret in secrets) {
        if (secret.length >= 3) {
            out = out.replace(secret, "***")
        }
    }
    return out
}
