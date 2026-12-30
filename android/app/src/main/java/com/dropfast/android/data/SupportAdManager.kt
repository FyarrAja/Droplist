package com.dropfast.android.data

import android.app.Activity
import android.content.Context
import com.dropfast.android.BuildConfig
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SupportAdState(
    val ready: Boolean = false,
    val loading: Boolean = false,
    val status: String = "Ketuk untuk memuat iklan dukungan opsional",
    val isTestUnit: Boolean = BuildConfig.ADMOB_USING_TEST_UNIT
)

object SupportAdManager {
    private var initialized = false
    private var rewardedAd: RewardedAd? = null
    private val _state = MutableStateFlow(SupportAdState())
    val state: StateFlow<SupportAdState> = _state.asStateFlow()

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        runCatching {
            MobileAds.initialize(context.applicationContext) {
                preload(context.applicationContext)
            }
        }.onFailure {
            _state.value = _state.value.copy(
                loading = false,
                ready = false,
                status = "Layanan iklan belum tersedia di perangkat ini"
            )
        }
    }

    fun preload(context: Context) {
        if (rewardedAd != null || _state.value.loading) return
        val unitId = BuildConfig.ADMOB_REWARDED_UNIT_ID
        if (unitId.isBlank()) return
        _state.value = _state.value.copy(loading = true, ready = false, status = "Memuat iklan dukungan...")
        RewardedAd.load(
            context.applicationContext,
            unitId,
            AdRequest.Builder().build(),
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) {
                    rewardedAd = ad
                    _state.value = _state.value.copy(
                        loading = false,
                        ready = true,
                        status = if (BuildConfig.ADMOB_USING_TEST_UNIT) {
                            "Siap (mode test AdMob; isi Rewarded Ad Unit ID asli saat rilis)"
                        } else {
                            "Siap ditonton untuk mendukung Dropfast"
                        }
                    )
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    rewardedAd = null
                    _state.value = _state.value.copy(
                        loading = false,
                        ready = false,
                        status = "Iklan belum tersedia (${error.code}). Coba lagi nanti."
                    )
                }
            }
        )
    }

    fun show(activity: Activity, onRewarded: () -> Unit) {
        val ad = rewardedAd
        if (ad == null) {
            preload(activity)
            return
        }
        rewardedAd = null
        _state.value = _state.value.copy(ready = false, status = "Menampilkan iklan dukungan...")
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                preload(activity)
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                _state.value = _state.value.copy(status = "Gagal menampilkan iklan (${adError.code})")
                preload(activity)
            }
        }
        ad.show(activity) {
            _state.value = _state.value.copy(status = "Terima kasih sudah mendukung Dropfast!")
            onRewarded()
        }
    }
}
