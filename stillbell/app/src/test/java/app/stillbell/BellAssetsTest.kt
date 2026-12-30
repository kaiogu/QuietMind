package app.stillbell

import app.stillbell.core.Bell
import java.io.DataInputStream
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The timer plans around the lengths in [Bell], so they have to match the files to the sample. */
@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class)
class BellAssetsTest {
    @Test
    fun `every bell is 44,1 kHz 16 bit stereo and exactly as long as stated`() {
        for (bell in Bell.entries) {
            val header = ByteArray(26)
            DataInputStream(RuntimeEnvironment.getApplication().resources.openRawResource(bell.audio)).use { it.readFully(header) }
            assertEquals("fLaC", String(header, 0, 4))
            // STREAMINFO: 20 bits sample rate, 3 bits channels - 1, 5 bits depth - 1, 36 bits sample count.
            val bits = (18 until 26).fold(0L) { acc, i -> (acc shl 8) or (header[i].toLong() and 0xFF) }
            assertEquals("${bell.id} rate", 44_100L, bits ushr 44)
            assertEquals("${bell.id} channels", 2L, ((bits ushr 41) and 0x7) + 1)
            assertEquals("${bell.id} depth", 16L, ((bits ushr 36) and 0x1F) + 1)
            assertEquals("${bell.id} length", bell.seconds * 44_100L, bits and 0xFFFFFFFFFL)
        }
    }
}
