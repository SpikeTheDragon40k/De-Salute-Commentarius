package dev.spike.desalute.security

/** The database key cannot be used, so the diary cannot be opened. */
class KeyUnavailableException(val reason: Reason, cause: Throwable? = null) :
    Exception("Database key unavailable: $reason", cause) {

    enum class Reason {
        /** The Keystore key or the wrapped-key file is gone. */
        MISSING,

        /** Android invalidated the Keystore key, e.g. because the screen lock was removed. */
        INVALIDATED,

        /** The wrapped-key file or the database does not match the key (tampered or damaged). */
        CORRUPT,
    }
}
