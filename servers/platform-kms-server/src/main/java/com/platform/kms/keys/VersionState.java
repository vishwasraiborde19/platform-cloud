package com.platform.kms.keys;

public enum VersionState {
    /** The version used for new encryptions (exactly one per key). */
    CURRENT,
    /** Superseded by a rotation; still decrypts existing data. */
    DECRYPT_ONLY,
    /** Material wiped; data encrypted under it is unrecoverable. */
    DESTROYED
}
