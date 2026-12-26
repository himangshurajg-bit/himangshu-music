package echo.music.iad1tya.echomusic.updater

import org.junit.Assert.assertEquals
import org.junit.Test

class UpdaterChangelogFilterTest {

  @Test
  fun classifyFeatureTitlesAsNewFeatures() {
    assertEquals(UpdaterSectionKind.NEW_FEATURES, classifyUpdaterSection("New features"))
    assertEquals(UpdaterSectionKind.NEW_FEATURES, classifyUpdaterSection("What's new?"))
    assertEquals(UpdaterSectionKind.NEW_FEATURES, classifyUpdaterSection("Enhancements"))
    assertEquals(UpdaterSectionKind.NEW_FEATURES, classifyUpdaterSection("Original Echo intro \u2014 back as selectable"))
    assertEquals(UpdaterSectionKind.NEW_FEATURES, classifyUpdaterSection("Highlights"))
    assertEquals(UpdaterSectionKind.NEW_FEATURES, classifyUpdaterSection("What changed"))
    assertEquals(UpdaterSectionKind.NEW_FEATURES, classifyUpdaterSection("Video intro"))
    assertEquals(UpdaterSectionKind.NEW_FEATURES, classifyUpdaterSection("New download progress bars"))
    assertEquals(UpdaterSectionKind.NEW_FEATURES, classifyUpdaterSection("Live download status chip"))
  }

  @Test
  fun classifyBugFixTitlesAsBugFixes() {
    assertEquals(UpdaterSectionKind.BUG_FIXES, classifyUpdaterSection("Bug fixes"))
    assertEquals(UpdaterSectionKind.BUG_FIXES, classifyUpdaterSection("Fixes"))
    assertEquals(UpdaterSectionKind.BUG_FIXES, classifyUpdaterSection("Download status chip fixed"))
    assertEquals(UpdaterSectionKind.BUG_FIXES, classifyUpdaterSection("Snowfall fixes"))
    assertEquals(UpdaterSectionKind.BUG_FIXES, classifyUpdaterSection("Playback quality fixed"))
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
    assertEquals(UpdaterSectionKind.OTHER, classifyUpdaterSection("Verification"))
    assertEquals(UpdaterSectionKind.OTHER, classifyUpdaterSection("Limitations"))
    assertEquals(UpdaterSectionKind.OTHER, classifyUpdaterSection("Notes"))
    assertEquals(UpdaterSectionKind.OTHER, classifyUpdaterSection("Downloads"))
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
