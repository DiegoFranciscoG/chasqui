package io.github.diegofranciscog.chasqui.catalog

private const val ACCENTED = "áàäâéèëêíìïîóòöôúùüûñ"
private const val PLAIN = "aaaaeeeeiiiioooouuuun"

/** Minúsculas sin tildes, para comparar nombres escritos de formas distintas. */
fun String.foldAccents(): String = buildString(length) {
    for (c in this@foldAccents.trim().lowercase()) {
        val i = ACCENTED.indexOf(c)
        append(if (i >= 0) PLAIN[i] else c)
    }
}
