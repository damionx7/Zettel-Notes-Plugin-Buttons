package org.eu.thedoc.zettelnotes.plugins.tinyasr;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.GZIPInputStream;

/**
 * Downloads TinyASR model files with HTTP resume, cancellation, integrity verification (size, SHA-256 and/or
 * Git blob SHA-1), and atomic gunzip unpacking.
 */
public final class TinyAsrDownloader {

  private static final int CONNECT_TIMEOUT_MS = 15_000;
  private static final int READ_TIMEOUT_MS = 30_000;
  private static final int BUFFER_SIZE = 32 * 1024;

  private TinyAsrDownloader() {
  }

  public interface ProgressListener {
    void onProgress(long downloadedBytes, long totalBytes);
  }

  static File partFileFor(File targetFile) {
    return new File(targetFile.getParentFile(), targetFile.getName() + ".part");
  }

  /**
   * Ensures both {@link TinyAsrModels#VAD} and the given language pack are downloaded and unpacked into
   * {@code modelsDir}.
   */
  public static void downloadPack(
      File modelsDir,
      TinyAsrModels.LanguagePack pack,
      ProgressListener listener,
      AtomicBoolean cancel) throws IOException {
    if (!modelsDir.exists() && !modelsDir.mkdirs()) {
      throw new IOException("Could not create models directory");
    }

    boolean needVad = !TinyAsrModels.isVadDownloaded(modelsDir);
    boolean needPack = !TinyAsrModels.isPackDownloaded(modelsDir, pack);
    long totalBytes = (needVad ? TinyAsrModels.VAD.compressedBytes : 0L)
        + (needPack ? pack.file.compressedBytes : 0L);
    long baseOffset = 0L;

    if (needVad) {
      long vadTotal = TinyAsrModels.VAD.compressedBytes;
      downloadModelFile(
          TinyAsrModels.VAD,
          TinyAsrModels.getVadFile(modelsDir),
          listener == null ? null : (done, ignored) -> listener.onProgress(done, totalBytes),
          cancel);
      baseOffset += vadTotal;
    }

    if (needPack) {
      final long offset = baseOffset;
      downloadModelFile(
          pack.file,
          TinyAsrModels.getModelFile(modelsDir, pack),
          listener == null ? null : (done, ignored) -> listener.onProgress(offset + done, totalBytes),
          cancel);
    }

    if (listener != null) {
      listener.onProgress(totalBytes, totalBytes);
    }
  }

  public static void downloadModelFile(
      TinyAsrModels.ModelFile model,
      File destination,
      ProgressListener listener,
      AtomicBoolean cancel) throws IOException {
    downloadFile(
        model.getUrl(),
        destination,
        model.compressedBytes,
        model.sha256,
        model.gitBlobSha1,
        true,
        listener,
        cancel);
  }

  /**
   * Downloads {@code urlString} into {@code destination} (using a sibling {@code .part} file for resume),
   * verifies size and checksums before unpacking, and atomically replaces {@code destination}.
   */
  public static void downloadFile(
      String urlString,
      File destination,
      long expectedBytes,
      String expectedSha256,
      String expectedGitBlobSha1,
      boolean gunzip,
      ProgressListener listener,
      AtomicBoolean cancel) throws IOException {
    File parent = destination.getParentFile();
    if (parent != null && !parent.exists() && !parent.mkdirs()) {
      throw new IOException("Could not create destination directory");
    }

    File partFile = partFileFor(destination);
    checkCancelled(cancel);

    long existing = partFile.isFile() ? partFile.length() : 0L;
    if (expectedBytes > 0 && existing > expectedBytes) {
      // Corrupt oversized partial file: start over.
      deleteQuietly(partFile);
      existing = 0L;
    }

    boolean needDownload = !(expectedBytes > 0 && existing == expectedBytes);
    if (needDownload) {
      fetchToPartFile(urlString, partFile, existing, expectedBytes, listener, cancel);
    }

    checkCancelled(cancel);
    verifyFile(partFile, expectedBytes, expectedSha256, expectedGitBlobSha1);

    checkCancelled(cancel);
    File tmpOut = new File(destination.getParentFile(), destination.getName() + ".tmp");
    try {
      if (gunzip) {
        gunzipFile(partFile, tmpOut, cancel);
      } else {
        copyFile(partFile, tmpOut, cancel);
      }
      if (!tmpOut.renameTo(destination)) {
        if (destination.exists() && !destination.delete()) {
          throw new IOException("Could not replace existing model file");
        }
        if (!tmpOut.renameTo(destination)) {
          throw new IOException("Could not move model file into place");
        }
      }
      deleteQuietly(partFile);
    } catch (IOException | RuntimeException e) {
      deleteQuietly(tmpOut);
      throw e;
    }
  }

  private static void fetchToPartFile(
      String urlString,
      File partFile,
      long existing,
      long expectedBytes,
      ProgressListener listener,
      AtomicBoolean cancel) throws IOException {
    HttpURLConnection conn = null;
    try {
      URL url = new URL(urlString);
      conn = (HttpURLConnection) url.openConnection();
      conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
      conn.setReadTimeout(READ_TIMEOUT_MS);
      conn.setInstanceFollowRedirects(true);
      if (existing > 0) {
        conn.setRequestProperty("Range", "bytes=" + existing + "-");
      }

      int code = conn.getResponseCode();
      boolean append;
      long downloaded;
      long totalBytes;

      if (code == HttpURLConnection.HTTP_PARTIAL && existing > 0) {
        append = true;
        downloaded = existing;
        long remaining = conn.getContentLengthLong();
        totalBytes = expectedBytes > 0 ? expectedBytes : (remaining >= 0 ? existing + remaining : -1L);
      } else if (code == HttpURLConnection.HTTP_OK) {
        append = false;
        downloaded = 0L;
        long contentLength = conn.getContentLengthLong();
        totalBytes = expectedBytes > 0 ? expectedBytes : contentLength;
      } else if (code == 416) {
        // Range not satisfiable: caller will verify existing bytes or delete on mismatch.
        if (expectedBytes > 0 && existing == expectedBytes) {
          return;
        }
        deleteQuietly(partFile);
        throw new IOException("Server rejected resume range (HTTP 416)");
      } else {
        throw new IOException("Download failed with HTTP " + code);
      }

      try (InputStream in = new BufferedInputStream(conn.getInputStream(), BUFFER_SIZE);
           OutputStream out = new BufferedOutputStream(new FileOutputStream(partFile, append), BUFFER_SIZE)) {
        byte[] buf = new byte[BUFFER_SIZE];
        int n;
        while ((n = in.read(buf)) != -1) {
          checkCancelled(cancel);
          out.write(buf, 0, n);
          downloaded += n;
          if (listener != null) {
            listener.onProgress(downloaded, totalBytes);
          }
        }
        out.flush();
      }
    } finally {
      if (conn != null) {
        conn.disconnect();
      }
    }
  }

  static void verifyFile(
      File file,
      long expectedBytes,
      String expectedSha256,
      String expectedGitBlobSha1) throws IOException {
    if (!file.isFile()) {
      throw new IOException("Downloaded file is missing");
    }

    long actualBytes = file.length();
    if (expectedBytes > 0 && actualBytes != expectedBytes) {
      deleteQuietly(file);
      throw new IOException("Download size mismatch: expected " + expectedBytes + " bytes, got " + actualBytes);
    }

    boolean checkSha256 = expectedSha256 != null && !expectedSha256.isEmpty();
    boolean checkGitSha1 = expectedGitBlobSha1 != null && !expectedGitBlobSha1.isEmpty();
    if (!checkSha256 && !checkGitSha1) {
      return;
    }

    try {
      MessageDigest sha256 = checkSha256 ? MessageDigest.getInstance("SHA-256") : null;
      MessageDigest sha1 = checkGitSha1 ? MessageDigest.getInstance("SHA-1") : null;
      if (sha1 != null) {
        byte[] header = ("blob " + actualBytes + "\0").getBytes(StandardCharsets.US_ASCII);
        sha1.update(header);
      }

      try (InputStream in = new BufferedInputStream(new FileInputStream(file), BUFFER_SIZE)) {
        byte[] buf = new byte[BUFFER_SIZE];
        int n;
        while ((n = in.read(buf)) != -1) {
          if (sha256 != null) {
            sha256.update(buf, 0, n);
          }
          if (sha1 != null) {
            sha1.update(buf, 0, n);
          }
        }
      }

      if (sha256 != null) {
        String actual = toHex(sha256.digest());
        if (!actual.equals(expectedSha256.toLowerCase(Locale.ROOT))) {
          deleteQuietly(file);
          throw new IOException("Download SHA-256 mismatch");
        }
      }

      if (sha1 != null) {
        String actual = toHex(sha1.digest());
        if (!actual.equals(expectedGitBlobSha1.toLowerCase(Locale.ROOT))) {
          deleteQuietly(file);
          throw new IOException("Download checksum mismatch");
        }
      }
    } catch (NoSuchAlgorithmException e) {
      throw new IOException("Hash algorithm unavailable", e);
    }
  }

  private static void gunzipFile(File src, File dst, AtomicBoolean cancel) throws IOException {
    try (InputStream raw = new BufferedInputStream(new FileInputStream(src), BUFFER_SIZE);
         InputStream in = new GZIPInputStream(raw, BUFFER_SIZE);
         OutputStream out = new BufferedOutputStream(new FileOutputStream(dst), BUFFER_SIZE)) {
      byte[] buf = new byte[BUFFER_SIZE];
      int n;
      while ((n = in.read(buf)) != -1) {
        checkCancelled(cancel);
        out.write(buf, 0, n);
      }
      out.flush();
    }
  }

  private static void copyFile(File src, File dst, AtomicBoolean cancel) throws IOException {
    try (InputStream in = new BufferedInputStream(new FileInputStream(src), BUFFER_SIZE);
         OutputStream out = new BufferedOutputStream(new FileOutputStream(dst), BUFFER_SIZE)) {
      byte[] buf = new byte[BUFFER_SIZE];
      int n;
      while ((n = in.read(buf)) != -1) {
        checkCancelled(cancel);
        out.write(buf, 0, n);
      }
      out.flush();
    }
  }

  private static void checkCancelled(AtomicBoolean cancel) {
    if (cancel != null && cancel.get()) {
      throw new CancellationException("Download cancelled");
    }
  }

  private static void deleteQuietly(File file) {
    if (file != null && file.exists()) {
      //noinspection ResultOfMethodCallIgnored
      file.delete();
    }
  }

  private static String toHex(byte[] bytes) {
    char[] hex = new char[bytes.length * 2];
    final char[] digits = "0123456789abcdef".toCharArray();
    for (int i = 0; i < bytes.length; i++) {
      int v = bytes[i] & 0xFF;
      hex[i * 2] = digits[v >>> 4];
      hex[i * 2 + 1] = digits[v & 0x0F];
    }
    return new String(hex);
  }

  /** Helper to compute lowercase SHA-256 hex of a file. */
  static String sha256Hex(File file) throws IOException {
    try {
      MessageDigest md = MessageDigest.getInstance("SHA-256");
      try (InputStream in = new DigestInputStream(new BufferedInputStream(new FileInputStream(file), BUFFER_SIZE), md)) {
        byte[] buf = new byte[BUFFER_SIZE];
        while (in.read(buf) != -1) {
          // digest updated by DigestInputStream
        }
      }
      return toHex(md.digest());
    } catch (NoSuchAlgorithmException e) {
      throw new IOException("SHA-256 unavailable", e);
    }
  }
}
