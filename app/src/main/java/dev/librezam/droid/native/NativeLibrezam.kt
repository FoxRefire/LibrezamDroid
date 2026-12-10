package dev.librezam.droid.native

class NativeException(message: String) : Exception(message)

object NativeLibrezam {
    @Volatile
    private var loaded = false

    fun recognize(audio: ByteArray, backend: String, optionsJson: String, tmpDir: String): String {
        ensureLoaded()
        return NativeBridge.recognizeNative(audio, backend, optionsJson, tmpDir)
    }

    private fun ensureLoaded() {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            System.loadLibrary("liblibrezam")
            System.loadLibrary("librezamjni")
            loaded = true
        }
    }
}

internal class NativeBridge {
    companion object {
        @JvmStatic
        external fun recognizeNative(
            audio: ByteArray,
            backend: String,
            optionsJson: String,
            tmpDir: String,
        ): String
    }
}
