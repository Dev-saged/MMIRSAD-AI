package ai.mirsad.models

import org.junit.Assert.*
import org.junit.Test

class CatalogTest {
 @Test fun everyFileIsPinned() {
  for (m in ModelCatalog.models) for (f in m.files) {
   assertTrue(f.name, Limits.sha256Hex(f.sha256)); assertTrue(f.url.startsWith("https://")); assertTrue(f.size > 0)
  }
 }
 @Test fun noModelOverLimit() = assertTrue(ModelCatalog.models.all { it.size <= Limits.MAX_MODEL })
 @Test fun memoryGuard() {
  val g = 1024 * Limits.MiB
  assertFalse(Limits.fits(1600 * Limits.MiB, 2 * g, false))
  assertTrue(Limits.fits(1600 * Limits.MiB, 3 * g, false))
  assertFalse(Limits.fits(1600 * Limits.MiB, 8 * g, lowRamDevice = true))
 }
}
