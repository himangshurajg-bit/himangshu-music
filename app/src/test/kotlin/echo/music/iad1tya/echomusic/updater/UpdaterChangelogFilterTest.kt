package echo.music.iad1tya.echomusic.updater

import org.junit.Assert.assertEquals
import org.junit.Test

class UpdaterChangelogFilterTest {

  @Test
  fun classifyFeatureTitlesAsNewFeatures() {
    assertEquals(UpdaterSectionKind.NEW_FEATURES, classifyUpdaterSection("New features"))
    assertEquals(UpdaterSectionKind.NEW_FEATURES, classifyUpdaterSection("What's new?"))
    assertEquals(UpdaterSectionKind.NEW_FEATURES, classifyUpdaterSection("Enhancements"))
  }

  @Test
  fun classifyBugFixTitlesAsBugFixes() {
    assertEquals(UpdaterSectionKind.BUG_FIXES, classifyUpdaterSection("Bug fixes"))
    assertEquals(UpdaterSectionKind.BUG_FIXES, classifyUpdaterSection("Fixes"))
  }

  @Test
  fun classifyEverythingElseAsOtherAndDropped() {
    assertEquals(UpdaterSectionKind.OTHER, classifyUpdaterSection("Preserved from before"))
    assertEquals(UpdaterSectionKind.OTHER, classifyUpdaterSection("Validation"))
    assertEquals(
      UpdaterSectionKind.OTHER,
      classifyUpdaterSection("Still yours to check on your phone")
    )
    assertEquals(UpdaterSectionKind.OTHER, classifyUpdaterSection(""))
    // A custom feature section with no feature/fix wording is dropped
    // generically rather than shown as noise; the release workflow buckets
    // it into "New features" when generating changelog.json.
    assertEquals(
      UpdaterSectionKind.OTHER,
      classifyUpdaterSection("Original Echo intro \u2014 back as selectable")
    )
  }

  @Test
  fun filterKeepsOnlyNewFeaturesAndBugFixesMergedAndDeduped() {
    val input =
      listOf(
        ChangelogSection("New features", listOf(" a ", "b")),
        ChangelogSection("Preserved from before", listOf("old stuff")),
        ChangelogSection("Bug fixes", listOf("c", "c")),
        ChangelogSection("What's new?", listOf("b", "d", "  ")),
        ChangelogSection("Validation", listOf("tests passed")),
        ChangelogSection("Fixed crashes", listOf("e"))
      )

    assertEquals(
      listOf(
        ChangelogSection("New features", listOf("a", "b", "d")),
        ChangelogSection("Bug fixes", listOf("c", "e"))
      ),
      input.onlyNewFeaturesAndBugFixes()
    )
  }

  @Test
  fun filterDropsSectionsLeftEmptyAndEmptyInput() {
    assertEquals(
      emptyList<ChangelogSection>(),
      listOf(ChangelogSection("Bug fixes", listOf(" ", ""))).onlyNewFeaturesAndBugFixes()
    )
    assertEquals(emptyList<ChangelogSection>(), emptyList<ChangelogSection>().onlyNewFeaturesAndBugFixes())
  }
}
