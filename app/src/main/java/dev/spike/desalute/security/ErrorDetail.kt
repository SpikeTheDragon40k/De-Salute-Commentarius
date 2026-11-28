package dev.spike.desalute.security

/**
 * A short technical description of an unexpected failure, safe to show and copy: exception class
 * names and messages from the Keystore, biometrics or SQLite, never values or keys.
 */
fun Throwable.technicalDetail(): String =
    generateSequence(this) { it.cause }
        .take(3)
        .joinToString(" ← ") { t -> t.javaClass.name.substringAfterLast('.') + (t.message?.let { ": " + it.take(160) } ?: "") }
