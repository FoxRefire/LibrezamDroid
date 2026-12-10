#include <jni.h>
#include <stdlib.h>
#include <string.h>

#include "liblibrezam.h"

static void throw_native(JNIEnv *env, const char *message) {
    jclass type = (*env)->FindClass(env, "dev/librezam/droid/native/NativeException");
    if (type == NULL) {
        return;
    }
    (*env)->ThrowNew(env, type, message != NULL ? message : "recognition failed");
    (*env)->DeleteLocalRef(env, type);
}

JNIEXPORT jstring JNICALL
Java_dev_librezam_droid_native_NativeBridge_recognizeNative(
    JNIEnv *env,
    jclass clazz,
    jbyteArray audio,
    jstring backend,
    jstring options_json,
    jstring tmp_dir
) {
    (void) clazz;
    if (tmp_dir != NULL) {
        const char *dir = (*env)->GetStringUTFChars(env, tmp_dir, NULL);
        if (dir != NULL) {
            setenv("TMPDIR", dir, 1);
            (*env)->ReleaseStringUTFChars(env, tmp_dir, dir);
        }
    }
    if (audio == NULL || backend == NULL) {
        throw_native(env, "audio and backend are required");
        return NULL;
    }

    jsize length = (*env)->GetArrayLength(env, audio);
    jbyte *bytes = (*env)->GetByteArrayElements(env, audio, NULL);
    const char *backend_utf = (*env)->GetStringUTFChars(env, backend, NULL);
    const char *options_utf = NULL;
    if (options_json != NULL) {
        options_utf = (*env)->GetStringUTFChars(env, options_json, NULL);
    }
    if (bytes == NULL || backend_utf == NULL) {
        if (bytes != NULL) {
            (*env)->ReleaseByteArrayElements(env, audio, bytes, JNI_ABORT);
        }
        if (backend_utf != NULL) {
            (*env)->ReleaseStringUTFChars(env, backend, backend_utf);
        }
        if (options_utf != NULL) {
            (*env)->ReleaseStringUTFChars(env, options_json, options_utf);
        }
        throw_native(env, "failed to read recognition input");
        return NULL;
    }

    char *out_json = NULL;
    char *out_error = NULL;
    int code = liblibrezam_recognize(
        (const uint8_t *) bytes,
        (size_t) length,
        backend_utf,
        options_utf,
        &out_json,
        &out_error
    );

    (*env)->ReleaseByteArrayElements(env, audio, bytes, JNI_ABORT);
    (*env)->ReleaseStringUTFChars(env, backend, backend_utf);
    if (options_utf != NULL) {
        (*env)->ReleaseStringUTFChars(env, options_json, options_utf);
    }

    jstring result = NULL;
    if (code == 0 && out_json != NULL) {
        result = (*env)->NewStringUTF(env, out_json);
    } else {
        throw_native(env, out_error != NULL ? out_error : "recognition failed");
    }
    if (out_json != NULL) {
        liblibrezam_string_free(out_json);
    }
    if (out_error != NULL) {
        liblibrezam_string_free(out_error);
    }
    return result;
}
