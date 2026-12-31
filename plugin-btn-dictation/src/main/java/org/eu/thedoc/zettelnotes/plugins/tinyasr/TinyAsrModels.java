package org.eu.thedoc.zettelnotes.plugins.tinyasr;

import android.content.Context;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Catalog of TinyASR language packs pinned to the Apache 2.0 commit in {@code tinyasr/native/build.sh}.
 * <p>
 * Each pack is verified by exact compressed byte size and Git blob SHA-1 before unpacking into the app's
 * no-backup storage directory. The optional paragraph-rewriting model ({@code tinypar.tpar.gz}) is
 * intentionally omitted because it rewrites earlier text at the end of a recording.
 */
public final class TinyAsrModels {

  public static final String COMMIT = "c2e03f26442ab2e4b9e14c3919a85eede2f86d84";
  public static final String BASE_URL =
      "https://raw.githubusercontent.com/dkaraush/tinyasr/" + COMMIT + "/models/";
  public static final String MODELS_DIR_NAME = "tinyasr";

  /** Shared voice activity detector required alongside every language pack. */
  public static final ModelFile VAD = new ModelFile(
      "silero_vad.onnx.gz",
      "silero_vad.onnx",
      1_936_861L,
      "a7c248644718ed29544de783889463a292995045",
      null);

  private static final List<LanguagePack> PACKS;
  private static final Map<String, LanguagePack> PACKS_BY_ID;
  private static final List<Language> LANGUAGES;
  private static final Map<String, Language> LANGUAGES_BY_CODE;

  static {
    List<LanguagePack> packs = Arrays.asList(
        pack("en-es-it-pt", 32_201_841L, "fa7fd4dd5521159511303a93b307cef17dfbd7b7", "en", "es", "it", "pt"),
        pack("fr-de", 32_274_593L, "12ade73014b8d33d2b7b12fa23b8e8fd5e9180e0", "fr", "de"),
        pack("en-ru-uk", 33_400_935L, "b3c9fc7d8f0270eaeae847dfb85d43e81450308f", "en", "ru", "uk"),
        pack("pl-cs-sk", 31_813_790L, "793fdfaa21522e330f0e2d62b8bd8154be4d40df", "pl", "cs", "sk"),
        pack("nl-sv-no-da-is-af", 38_278_216L, "3899856af968762647f00c6d296a93497e87b93b", "nl", "sv", "no", "da", "is", "af"),
        pack("bg-sr-hr-bs-sl-mk", 36_792_926L, "b9ac452fb4267758da0232cb4420d6fa2fa7e804", "bg", "sr", "hr", "bs", "sl", "mk"),
        pack("hu-fi-et", 37_774_766L, "06470ed242f8447ce4fbd9ff5474ab6a1bc18161", "hu", "fi", "et"),
        pack("ro-sq", 36_809_390L, "46092b338d97dc2892daa5025f33ea5ce5cccf6c", "ro", "sq"),
        pack("lt-lv", 36_807_639L, "86b59bf69fd4cba0d93dbf651f8c6f20320f57d8", "lt", "lv"),
        pack("el", 35_845_004L, "5818dac493899ecc51719473660717419e3ff072", "el"),
        pack("be", 36_771_925L, "4511fad2161cfce94c09f848f9a7ce9930f0c2af", "be"),
        pack("tr-az", 31_313_514L, "1aaa2c366bd33dc6d269f126d5704a2b4aecc2c7", "tr", "az"),
        pack("ar", 31_288_207L, "e5b5af55e1ffcb6a8810ac80c3f84070c519e02d", "ar"),
        pack("he", 37_799_563L, "31950e1a4d12af7f8964f91aefaf7d0b8449eb45", "he"),
        pack("fa", 35_815_700L, "548616f1c77cf1bc24e23b851b1d4f83310f2871", "fa"),
        pack("en-fa", 30_111_631L, "7e05ada18689b74815f301c02157c898bbd855a5", "en", "fa"),
        pack("ku", 36_787_172L, "de6b8d4792a4e1aaaba0ccf8cc228ff0fa72f65a", "ku"),
        pack("hi-mr-ur", 31_845_599L, "27176a4e7ca0cb5f1b4fe709a5c60c257c372aeb", "hi", "mr", "ur"),
        pack("bn", 35_834_382L, "ee34ebaeaf5d2688142e9a1fb9daab21744f19a0", "bn"),
        pack("gu-bn-pa-si-or-as", 38_290_793L, "55dd275c1bdfaf5ed1d01f5681bac8d145a0c1f2", "gu", "bn", "pa", "si", "or", "as"),
        pack("ta-te-kn-ml", 38_749_394L, "023013fca051f4992c716fc187a42eb3ffd15deb", "ta", "te", "kn", "ml"),
        pack("zh", 37_248_441L, "ba43ae0609a817720c61a403bf7f7dd3039740b4", "zh"),
        pack("yue", 39_728_127L, "072482a3ba57013df0d1028769ff7af8dfa1e42d", "yue"),
        pack("ja", 38_764_152L, "72c82e4d2acc91d8a00adabec8f50d2e7c1266e4", "ja"),
        pack("ko", 37_771_646L, "f9bdfb76ffc02fc10a2ae16b1b759f62f5679b08", "ko"),
        pack("vi", 36_794_081L, "eeb9ddeb0ea627bf6e808eb1381d3c5a2d6fd790", "vi"),
        pack("th-lo", 36_804_890L, "63c26a1290c918b402e7cb198f3a9e934bc73ff5", "th", "lo"),
        pack("id-ms", 31_307_751L, "e62b09365ba24bfeb475a8704dd6c37104669bf6", "id", "ms"),
        pack("my", 35_838_550L, "43675ed1906ef782fd3e6638925d9512b7a50d9a", "my"),
        pack("en-km", 30_127_841L, "d27d2c9df9ecf6fdb60a7a4f5a08e22a402c2264", "en", "km"),
        pack("am", 36_730_123L, "16a7dd25be899759c681947841406842d7687f32", "am"),
        pack("ka-hy", 36_813_389L, "912d07579523bce90740b97f6c34507873ecd3dd", "ka", "hy"),
        pack("kk-ky", 37_766_871L, "2c7ee4f5d434a94861f4b47bc2fa406a59605ee1", "kk", "ky"),
        pack("uz", 34_192_850L, "c401f86636f691edb358866ac1deafed68cc812f", "uz"),
        pack("tg", 36_742_404L, "4890e8659d226ac50c34392eb592f522c1387aa7", "tg"),
        pack("tk", 36_778_359L, "4747052681da3087fc354083ac8924fad98e2e24", "tk"),
        pack("tt-ba", 37_754_690L, "a1416247f9cfb009222f5ae4fe6ee2463b132fdb", "tt", "ba"),
        pack("mn", 36_715_471L, "a41a44c3da359041fa0ba9e0a9220cd4bd11a799", "mn")
    );

    Map<String, LanguagePack> packsById = new LinkedHashMap<>();
    for (LanguagePack p : packs) {
      packsById.put(p.id, p);
    }
    PACKS = Collections.unmodifiableList(packs);
    PACKS_BY_ID = Collections.unmodifiableMap(packsById);

    // Primary language -> display name -> default pack (first pack containing the language wins).
    List<Language> languages = new ArrayList<>();
    Map<String, Language> byCode = new LinkedHashMap<>();
    addLanguage(languages, byCode, "en", "English", "en-es-it-pt");
    addLanguage(languages, byCode, "af", "Afrikaans", "nl-sv-no-da-is-af");
    addLanguage(languages, byCode, "sq", "Albanian", "ro-sq");
    addLanguage(languages, byCode, "am", "Amharic", "am");
    addLanguage(languages, byCode, "ar", "Arabic", "ar");
    addLanguage(languages, byCode, "hy", "Armenian", "ka-hy");
    addLanguage(languages, byCode, "as", "Assamese", "gu-bn-pa-si-or-as");
    addLanguage(languages, byCode, "az", "Azerbaijani", "tr-az");
    addLanguage(languages, byCode, "ba", "Bashkir", "tt-ba");
    addLanguage(languages, byCode, "be", "Belarusian", "be");
    addLanguage(languages, byCode, "bn", "Bengali", "bn");
    addLanguage(languages, byCode, "bs", "Bosnian", "bg-sr-hr-bs-sl-mk");
    addLanguage(languages, byCode, "bg", "Bulgarian", "bg-sr-hr-bs-sl-mk");
    addLanguage(languages, byCode, "my", "Burmese", "my");
    addLanguage(languages, byCode, "yue", "Cantonese", "yue");
    addLanguage(languages, byCode, "zh", "Chinese", "zh");
    addLanguage(languages, byCode, "hr", "Croatian", "bg-sr-hr-bs-sl-mk");
    addLanguage(languages, byCode, "cs", "Czech", "pl-cs-sk");
    addLanguage(languages, byCode, "da", "Danish", "nl-sv-no-da-is-af");
    addLanguage(languages, byCode, "nl", "Dutch", "nl-sv-no-da-is-af");
    addLanguage(languages, byCode, "et", "Estonian", "hu-fi-et");
    addLanguage(languages, byCode, "fi", "Finnish", "hu-fi-et");
    addLanguage(languages, byCode, "fr", "French", "fr-de");
    addLanguage(languages, byCode, "ka", "Georgian", "ka-hy");
    addLanguage(languages, byCode, "de", "German", "fr-de");
    addLanguage(languages, byCode, "el", "Greek", "el");
    addLanguage(languages, byCode, "gu", "Gujarati", "gu-bn-pa-si-or-as");
    addLanguage(languages, byCode, "he", "Hebrew", "he");
    addLanguage(languages, byCode, "hi", "Hindi", "hi-mr-ur");
    addLanguage(languages, byCode, "hu", "Hungarian", "hu-fi-et");
    addLanguage(languages, byCode, "is", "Icelandic", "nl-sv-no-da-is-af");
    addLanguage(languages, byCode, "id", "Indonesian", "id-ms");
    addLanguage(languages, byCode, "it", "Italian", "en-es-it-pt");
    addLanguage(languages, byCode, "ja", "Japanese", "ja");
    addLanguage(languages, byCode, "kn", "Kannada", "ta-te-kn-ml");
    addLanguage(languages, byCode, "kk", "Kazakh", "kk-ky");
    addLanguage(languages, byCode, "km", "Khmer", "en-km");
    addLanguage(languages, byCode, "ko", "Korean", "ko");
    addLanguage(languages, byCode, "ku", "Kurdish", "ku");
    addLanguage(languages, byCode, "ky", "Kyrgyz", "kk-ky");
    addLanguage(languages, byCode, "lo", "Lao", "th-lo");
    addLanguage(languages, byCode, "lv", "Latvian", "lt-lv");
    addLanguage(languages, byCode, "lt", "Lithuanian", "lt-lv");
    addLanguage(languages, byCode, "mk", "Macedonian", "bg-sr-hr-bs-sl-mk");
    addLanguage(languages, byCode, "ms", "Malay", "id-ms");
    addLanguage(languages, byCode, "ml", "Malayalam", "ta-te-kn-ml");
    addLanguage(languages, byCode, "mr", "Marathi", "hi-mr-ur");
    addLanguage(languages, byCode, "mn", "Mongolian", "mn");
    addLanguage(languages, byCode, "no", "Norwegian", "nl-sv-no-da-is-af");
    addLanguage(languages, byCode, "or", "Odia", "gu-bn-pa-si-or-as");
    addLanguage(languages, byCode, "fa", "Persian", "fa");
    addLanguage(languages, byCode, "pl", "Polish", "pl-cs-sk");
    addLanguage(languages, byCode, "pt", "Portuguese", "en-es-it-pt");
    addLanguage(languages, byCode, "pa", "Punjabi", "gu-bn-pa-si-or-as");
    addLanguage(languages, byCode, "ro", "Romanian", "ro-sq");
    addLanguage(languages, byCode, "ru", "Russian", "en-ru-uk");
    addLanguage(languages, byCode, "sr", "Serbian", "bg-sr-hr-bs-sl-mk");
    addLanguage(languages, byCode, "si", "Sinhala", "gu-bn-pa-si-or-as");
    addLanguage(languages, byCode, "sk", "Slovak", "pl-cs-sk");
    addLanguage(languages, byCode, "sl", "Slovenian", "bg-sr-hr-bs-sl-mk");
    addLanguage(languages, byCode, "es", "Spanish", "en-es-it-pt");
    addLanguage(languages, byCode, "sv", "Swedish", "nl-sv-no-da-is-af");
    addLanguage(languages, byCode, "tg", "Tajik", "tg");
    addLanguage(languages, byCode, "ta", "Tamil", "ta-te-kn-ml");
    addLanguage(languages, byCode, "te", "Telugu", "ta-te-kn-ml");
    addLanguage(languages, byCode, "th", "Thai", "th-lo");
    addLanguage(languages, byCode, "tr", "Turkish", "tr-az");
    addLanguage(languages, byCode, "tk", "Turkmen", "tk");
    addLanguage(languages, byCode, "uk", "Ukrainian", "en-ru-uk");
    addLanguage(languages, byCode, "ur", "Urdu", "hi-mr-ur");
    addLanguage(languages, byCode, "uz", "Uzbek", "uz");
    addLanguage(languages, byCode, "vi", "Vietnamese", "vi");

    LANGUAGES = Collections.unmodifiableList(languages);
    LANGUAGES_BY_CODE = Collections.unmodifiableMap(byCode);
  }

  private TinyAsrModels() {
  }

  private static LanguagePack pack(
      String id, long compressedBytes, String gitBlobSha1, String... languageCodes) {
    ModelFile file = new ModelFile(
        id + ".tzf.gz",
        id + ".tzf",
        compressedBytes,
        gitBlobSha1,
        null);
    return new LanguagePack(id, file, Arrays.asList(languageCodes));
  }

  private static void addLanguage(
      List<Language> out, Map<String, Language> byCode, String code, String name, String packId) {
    LanguagePack pack = PACKS_BY_ID.get(packId);
    if (pack == null) {
      throw new IllegalStateException("Unknown pack: " + packId);
    }
    Language lang = new Language(code, name, pack);
    out.add(lang);
    byCode.put(code, lang);
  }

  /** All downloadable language packs (excluding VAD and paragraph model). */
  public static List<LanguagePack> getPacks() {
    return PACKS;
  }

  /** All supported languages (English first, then alphabetical by display name). */
  public static List<Language> getLanguages() {
    return LANGUAGES;
  }

  public static LanguagePack findPack(String packId) {
    return packId == null ? null : PACKS_BY_ID.get(packId);
  }

  public static Language findLanguage(String code) {
    return code == null ? null : LANGUAGES_BY_CODE.get(code);
  }

  /** Directory where downloaded models are kept, excluded from Android backups. */
  public static File getModelsDir(Context context) {
    return new File(context.getNoBackupFilesDir(), MODELS_DIR_NAME);
  }

  public static File getVadFile(File modelsDir) {
    return new File(modelsDir, VAD.localFileName);
  }

  public static File getModelFile(File modelsDir, LanguagePack pack) {
    return new File(modelsDir, pack.file.localFileName);
  }

  public static boolean isVadDownloaded(File modelsDir) {
    File f = getVadFile(modelsDir);
    return f.isFile() && f.length() > 0;
  }

  public static boolean isPackDownloaded(File modelsDir, LanguagePack pack) {
    File f = getModelFile(modelsDir, pack);
    return f.isFile() && f.length() > 0;
  }

  public static boolean isLanguageReady(File modelsDir, Language language) {
    return isVadDownloaded(modelsDir) && isPackDownloaded(modelsDir, language.pack);
  }

  public static boolean deletePack(File modelsDir, LanguagePack pack) {
    File model = getModelFile(modelsDir, pack);
    File part = TinyAsrDownloader.partFileFor(model);
    boolean deleted = !model.exists() || model.delete();
    if (part.exists()) {
      deleted &= part.delete();
    }
    return deleted;
  }

  /** Metadata for a single downloadable gzipped model file. */
  public static final class ModelFile {
    public final String remoteFileName;
    public final String localFileName;
    public final long compressedBytes;
    /** Git blob SHA-1 of the compressed file at {@link #COMMIT}. */
    public final String gitBlobSha1;
    /** Optional lowercase hex SHA-256 of the compressed file. */
    public final String sha256;

    public ModelFile(
        String remoteFileName,
        String localFileName,
        long compressedBytes,
        String gitBlobSha1,
        String sha256) {
      this.remoteFileName = remoteFileName;
      this.localFileName = localFileName;
      this.compressedBytes = compressedBytes;
      this.gitBlobSha1 = gitBlobSha1;
      this.sha256 = sha256;
    }

    public String getUrl() {
      return BASE_URL + remoteFileName;
    }
  }

  /** A downloadable {@code .tzf} pack containing one or more languages. */
  public static final class LanguagePack {
    public final String id;
    public final ModelFile file;
    public final List<String> languageCodes;

    LanguagePack(String id, ModelFile file, List<String> languageCodes) {
      this.id = id;
      this.file = file;
      this.languageCodes = Collections.unmodifiableList(languageCodes);
    }

    public long getCompressedBytes() {
      return file.compressedBytes;
    }
  }

  /** One user-selectable language backed by a {@link LanguagePack}. */
  public static final class Language {
    public final String code;
    public final String displayName;
    public final LanguagePack pack;

    Language(String code, String displayName, LanguagePack pack) {
      this.code = code;
      this.displayName = displayName;
      this.pack = pack;
    }
  }
}
