#include <jni.h>
#include <stddef.h>
#include <stdint.h>

/*
 * Overwrites every byte of [buf] via a volatile pointer + compiler barrier so
 * dead-store elimination cannot strip the wipe in -O2/-O3 release builds.
 */
static void secure_zero_bytes(uint8_t *buf, size_t len) {
    volatile uint8_t *p = (volatile uint8_t *) buf;
    for (size_t i = 0; i < len; ++i) {
        p[i] = 0;
    }
    __asm__ __volatile__("" : : "r"(p) : "memory");
}

JNIEXPORT void JNICALL
Java_io_github_gvrgowtham_securopass_security_NativeMemoryWiper_nativeWipe(
    JNIEnv *env,
    jclass clazz,
    jbyteArray array
) {
    (void) clazz;
    if (array == NULL) {
        return;
    }

    jsize len = (*env)->GetArrayLength(env, array);
    if (len <= 0) {
        return;
    }

    jbyte *elements = (*env)->GetByteArrayElements(env, array, NULL);
    if (elements == NULL) {
        return;
    }

    secure_zero_bytes((uint8_t *) elements, (size_t) len);
    /* Mode 0 copies the zeroed buffer back into the Java ByteArray and frees any copy. */
    (*env)->ReleaseByteArrayElements(env, array, elements, 0);
}
