package io.github.gvrgowtham.securopass.security

import java.util.Arrays

/**
 * Compiler-safe sensitive byte-array wiping backed by the minimal 16 KB-aligned
 * native C library (`libsecuropass_native.so`). Falls back transparently to
 * [Arrays.fill] when running host JVM unit tests without Android JNI libraries.
 */
internal object NativeMemoryWiper {
    private val nativeAvailable: Boolean = try {
        System.loadLibrary("securopass_native")
        true
    } catch (_: UnsatisfiedLinkError) {
        false
    } catch (_: SecurityException) {
        false
    }

    @JvmStatic
    private external fun nativeWipe(bytes: ByteArray)

    fun wipe(bytes: ByteArray?) {
        if (bytes == null || bytes.isEmpty()) return
        if (nativeAvailable) {
            nativeWipe(bytes)
        } else {
            Arrays.fill(bytes, 0.toByte())
        }
    }
}
