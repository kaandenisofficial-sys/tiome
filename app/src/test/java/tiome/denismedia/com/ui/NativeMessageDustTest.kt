package tiome.denismedia.com.ui

import org.junit.Assert.*
import org.junit.Test

class NativeMessageDustTest {
    @Test fun GridIsBoundedAndCoversTheExactBitmap() {
        val tiles = nativeDustTiles(1080, 173, 123)
        assertEquals(144, tiles.size)
        assertEquals(1080 * 173, tiles.sumOf { it.width * it.height })
        assertTrue(tiles.all { it.left >= 0 && it.top >= 0 && it.left + it.width <= 1080 && it.top + it.height <= 173 })
    }
    @Test fun TinyOrEmptyRowsHaveNoInvalidOrZeroSizedFragments() {
        assertTrue(nativeDustTiles(0, 10, 1).isEmpty())
        assertTrue(nativeDustTiles(-1, 10, 1).isEmpty())
        assertEquals(1, nativeDustTiles(1, 1, 1).size)
        assertTrue(nativeDustTiles(3, 2, 1).all { it.width == 1 && it.height == 1 })
    }
    @Test fun EveryTileStartsWholeAndFinishesInvisible() {
        nativeDustTiles(400, 80, 17).forEach {
            assertEquals(0f, it.phase(0f), 0f)
            assertEquals(1f, it.phase(1f), 0f)
            assertTrue(it.delay in 0f..0.24f)
        }
    }
    @Test fun ParticlesAreDeterministicAndPhasesAlwaysIncrease() {
        val tiles = nativeDustTiles(720, 900, -12)
        assertEquals(tiles, nativeDustTiles(720, 900, -12))
        tiles.forEach { assertTrue(it.phase(.2f) <= it.phase(.5f) && it.phase(.5f) <= it.phase(.8f)) }
    }
}
