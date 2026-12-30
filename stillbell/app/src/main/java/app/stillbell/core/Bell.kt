package app.stillbell.core

import androidx.annotation.RawRes
import androidx.annotation.StringRes
import app.stillbell.R

/**
 * The bells that ship with the app.
 *
 * [id] is stored in settings, so never change one. [seconds] is the exact length of the file: the audio
 * tooling pads every bell to a whole second, and BellAssetsTest checks that the two agree.
 */
enum class Bell(
    val id: String,
    @param:StringRes val label: Int,
    @param:StringRes val about: Int,
    @param:RawRes val audio: Int,
    val seconds: Int,
) {
    LargeBowl("bowl_large", R.string.bell_bowl_large, R.string.bell_bowl_large_about, R.raw.bowl_large, 20),
    SmallBowl("bowl_small", R.string.bell_bowl_small, R.string.bell_bowl_small_about, R.raw.bowl_small, 15),
    DeepGong("gong_deep", R.string.bell_gong_deep, R.string.bell_gong_deep_about, R.raw.gong_deep, 28),
    WarmGong("gong_warm", R.string.bell_gong_warm, R.string.bell_gong_warm_about, R.raw.gong_warm, 24),
    Chime("chime", R.string.bell_chime, R.string.bell_chime_about, R.raw.chime, 16),
    Tingsha("tingsha", R.string.bell_tingsha, R.string.bell_tingsha_about, R.raw.tingsha, 14);

    val durationMs: Long get() = seconds * 1000L

    companion object {
        fun of(id: String?): Bell? = entries.find { it.id == id }
    }
}
