package com.vamshi.field.ui.util

/**
 * Parses a comma-separated id list route argument (`testIds=a,b,c`). Blank entries are dropped;
 * order is kept so a caller can show the ids as they were chosen.
 */
fun parseIdListArg(raw: String?): Set<String> =
    raw?.split(",")
        ?.mapNotNull { it.trim().takeIf { s -> s.isNotEmpty() } }
        ?.toCollection(LinkedHashSet())
        ?: emptySet()
