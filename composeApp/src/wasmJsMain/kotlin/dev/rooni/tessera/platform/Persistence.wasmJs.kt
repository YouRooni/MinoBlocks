package dev.rooni.tessera.platform

@JsFun("(k) => { try { const v = window.localStorage.getItem(k); if (v !== null) return v; } catch (e) {} try { const m = document.cookie.match(new RegExp('(?:^|; )' + k + '=([^;]*)')); return m ? decodeURIComponent(m[1]) : null; } catch (e) { return null; } }")
private external fun jsReadStorage(key: String): String?

@JsFun("(k, v) => { try { window.localStorage.setItem(k, v); return; } catch (e) {} try { document.cookie = k + '=' + encodeURIComponent(v) + '; max-age=31536000; path=/; SameSite=Lax'; } catch (e) {} }")
private external fun jsWriteStorage(key: String, value: String)

@JsFun("(k) => { try { window.localStorage.removeItem(k); } catch (e) {} try { document.cookie = k + '=; max-age=0; path=/; SameSite=Lax'; } catch (e) {} }")
private external fun jsRemoveStorage(key: String)

private class WebKeyValueStore : KeyValueStore {
    override fun getString(key: String): String? = jsReadStorage(key)

    override fun putString(key: String, value: String) {
        jsWriteStorage(key, value)
    }

    override fun remove(key: String) {
        jsRemoveStorage(key)
    }
}

actual fun createKeyValueStore(): KeyValueStore = WebKeyValueStore()
