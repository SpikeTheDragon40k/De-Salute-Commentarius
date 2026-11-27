package dev.spike.desalute.backup

class BackupException(val reason: Reason, cause: Throwable? = null) : Exception("Backup: $reason", cause) {
    enum class Reason {
        /** Not a De Salute backup file at all. */
        NOT_A_BACKUP,

        /** Made by a newer version of the app. */
        UNSUPPORTED_VERSION,

        /** Truncated or with an impossible header. */
        DAMAGED,

        /** Wrong passphrase, or the file was changed after it was made (GCM cannot tell which). */
        AUTHENTICATION_FAILED,

        /** Decrypted, but the content is not a valid diary. */
        INVALID_CONTENT,

        TOO_LARGE,
    }
}
