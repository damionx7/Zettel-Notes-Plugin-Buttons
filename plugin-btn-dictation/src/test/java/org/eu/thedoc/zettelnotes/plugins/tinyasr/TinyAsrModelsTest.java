package org.eu.thedoc.zettelnotes.plugins.tinyasr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TinyAsrModelsTest {

  @Test
  void englishIsFirstAndSupported() {
    assertFalse(TinyAsrModels.getLanguages().isEmpty());
    assertEquals("en", TinyAsrModels.getLanguages().get(0).code);
    assertEquals("English", TinyAsrModels.getLanguages().get(0).displayName);
    assertNotNull(TinyAsrModels.findLanguage("en"));
  }

  @Test
  void catalanAndTagalogAreAbsent() {
    assertNull(TinyAsrModels.findLanguage("ca"));
    assertNull(TinyAsrModels.findLanguage("tl"));
  }

  @Test
  void allPacksPinToApacheCommitAndExcludeParagraphModel() {
    assertTrue(TinyAsrModels.VAD.getUrl().contains(TinyAsrModels.COMMIT));
    assertEquals(40, TinyAsrModels.VAD.gitBlobSha1.length());
    assertTrue(TinyAsrModels.VAD.compressedBytes > 0);

    for (TinyAsrModels.LanguagePack pack : TinyAsrModels.getPacks()) {
      assertFalse(pack.id.contains("tinypar"));
      assertTrue(pack.file.getUrl().startsWith("https://raw.githubusercontent.com/dkaraush/tinyasr/"
          + TinyAsrModels.COMMIT + "/models/"));
      assertTrue(pack.file.compressedBytes > 0);
      assertEquals(40, pack.file.gitBlobSha1.length());
      assertFalse(pack.languageCodes.isEmpty());
    }
  }

  @Test
  void everyLanguageMapsToValidPackContainingItsCode() {
    for (TinyAsrModels.Language lang : TinyAsrModels.getLanguages()) {
      assertNotNull(lang.pack);
      assertTrue(lang.pack.languageCodes.contains(lang.code),
          "Pack " + lang.pack.id + " should contain " + lang.code);
    }
  }

  @Test
  void downloadedAndDeleteHelpersWork(@TempDir File dir) throws IOException {
    TinyAsrModels.Language en = TinyAsrModels.findLanguage("en");
    assertNotNull(en);
    assertFalse(TinyAsrModels.isVadDownloaded(dir));
    assertFalse(TinyAsrModels.isPackDownloaded(dir, en.pack));
    assertFalse(TinyAsrModels.isLanguageReady(dir, en));

    Files.write(TinyAsrModels.getVadFile(dir).toPath(), new byte[] {1, 2, 3});
    Files.write(TinyAsrModels.getModelFile(dir, en.pack).toPath(), new byte[] {4, 5, 6});
    Files.write(TinyAsrDownloader.partFileFor(TinyAsrModels.getModelFile(dir, en.pack)).toPath(), new byte[] {7});

    assertTrue(TinyAsrModels.isVadDownloaded(dir));
    assertTrue(TinyAsrModels.isPackDownloaded(dir, en.pack));
    assertTrue(TinyAsrModels.isLanguageReady(dir, en));

    assertTrue(TinyAsrModels.deletePack(dir, en.pack));
    assertFalse(TinyAsrModels.isPackDownloaded(dir, en.pack));
    assertFalse(TinyAsrDownloader.partFileFor(TinyAsrModels.getModelFile(dir, en.pack)).exists());
    assertTrue(TinyAsrModels.isVadDownloaded(dir));
  }
}
