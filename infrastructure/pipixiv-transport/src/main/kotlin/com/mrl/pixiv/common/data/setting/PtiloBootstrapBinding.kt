package com.mrl.pixiv.common.data.setting

/** Binding for OkHttpEch's bootstrap default, without including PiPixiv's app preference model. */
internal object UserPreference {
    object BypassSetting {
        object ECH {
            const val DEFAULT_DOH_URL = "https://223.5.5.5/resolve"
        }
    }
}
