package io.github.diegofranciscog.chasqui.server

/** Configuración por variables de entorno. Si falta un secreto el servidor no arranca. */
data class Config(
    val port: Int,
    val databaseUrl: String,
    val databaseUser: String,
    val databasePassword: String,
    val publicUrl: String,
    val viewerOrigins: List<String>,
    val trustProxy: Boolean,
) {
    companion object {
        fun from(env: Map<String, String>): Config {
            fun required(name: String) = env[name]?.takeIf { it.isNotBlank() } ?: error("Falta la variable $name")
            val origins = required("CHASQUI_VIEWER_ORIGINS").split(',').map { it.trim() }.filter { it.isNotEmpty() }
            require(origins.none { '*' in it }) { "CHASQUI_VIEWER_ORIGINS no admite comodines" }
            return Config(
                port = env["PORT"]?.toInt() ?: 8080,
                databaseUrl = required("CHASQUI_DB_URL"),
                databaseUser = required("CHASQUI_DB_USER"),
                databasePassword = required("CHASQUI_DB_PASSWORD"),
                publicUrl = required("CHASQUI_PUBLIC_URL").trimEnd('/'),
                viewerOrigins = origins,
                trustProxy = env["CHASQUI_TRUST_PROXY"] == "true",
            )
        }
    }
}
