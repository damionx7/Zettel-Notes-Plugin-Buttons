package org.eu.thedoc.zettelnotes.plugins.tinyasr;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.GZIPOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TinyAsrDownloaderTest {

  private HttpServer server;

  @AfterEach
  void tearDown() {
    if (server != null) {
      server.stop(0);
    }
  }

  private String startServer(byte[] payload, AtomicBoolean rangeSeen) throws IOException {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/model.gz", exchange -> {
      String range = exchange.getRequestHeaders().getFirst("Range");
      if (range != null && range.startsWith("bytes=") && range.endsWith("-")) {
        int start = Integer.parseInt(range.substring(6, range.length() - 1));
        if (rangeSeen != null) {
          rangeSeen.set(true);
        }
        byte[] slice = Arrays.copyOfRange(payload, start, payload.length);
        exchange.sendResponseHeaders(206, slice.length);
        try (OutputStream os = exchange.getResponseBody()) {
          os.write(slice);
        }
      } else {
        exchange.sendResponseHeaders(200, payload.length);
        try (OutputStream os = exchange.getResponseBody()) {
          os.write(payload);
        }
      }
    });
    server.start();
    return "http://127.0.0.1:" + server.getAddress().getPort() + "/model.gz";
  }

  private static byte[] gzip(byte[] raw) throws IOException {
    ByteArrayOutputStream bos = new ByteArrayOutputStream();
    try (GZIPOutputStream gos = new GZIPOutputStream(bos)) {
      gos.write(raw);
    }
    return bos.toByteArray();
  }

  private static String sha256(byte[] data) throws Exception {
    return toHex(MessageDigest.getInstance("SHA-256").digest(data));
  }

  private static String gitBlobSha1(byte[] data) throws Exception {
    MessageDigest md = MessageDigest.getInstance("SHA-1");
    md.update(("blob " + data.length + "\0").getBytes(StandardCharsets.US_ASCII));
    md.update(data);
    return toHex(md.digest());
  }

  private static String toHex(byte[] bytes) {
    StringBuilder sb = new StringBuilder(bytes.length * 2);
    for (byte b : bytes) {
      sb.append(String.format("%02x", b & 0xFF));
    }
    return sb.toString();
  }

  @Test
  void downloadsVerifiesAndUnpacksGzip(@TempDir File dir) throws Exception {
    byte[] raw = "tinyasr-test-model-bytes".getBytes(StandardCharsets.UTF_8);
    byte[] gz = gzip(raw);
    String url = startServer(gz, null);
    File dest = new File(dir, "en.tzf");
    AtomicInteger progressCalls = new AtomicInteger();

    TinyAsrDownloader.downloadFile(
        url,
        dest,
        gz.length,
        sha256(gz),
        gitBlobSha1(gz),
        true,
        (done, total) -> progressCalls.incrementAndGet(),
        new AtomicBoolean(false));

    assertArrayEquals(raw, Files.readAllBytes(dest.toPath()));
    assertFalse(TinyAsrDownloader.partFileFor(dest).exists());
    assertTrue(progressCalls.get() > 0);
  }

  @Test
  void rejectsBadSha256AndDeletesPartFile(@TempDir File dir) throws Exception {
    byte[] gz = gzip("valid-data".getBytes(StandardCharsets.UTF_8));
    String url = startServer(gz, null);
    File dest = new File(dir, "bad-sha256.tzf");

    assertThrows(IOException.class, () -> TinyAsrDownloader.downloadFile(
        url,
        dest,
        gz.length,
        "0".repeat(64),
        null,
        true,
        null,
        null));

    assertFalse(dest.exists());
    assertFalse(TinyAsrDownloader.partFileFor(dest).exists());
  }

  @Test
  void rejectsBadGitBlobSha1AndDeletesPartFile(@TempDir File dir) throws Exception {
    byte[] gz = gzip("valid-data".getBytes(StandardCharsets.UTF_8));
    String url = startServer(gz, null);
    File dest = new File(dir, "bad-sha1.tzf");

    assertThrows(IOException.class, () -> TinyAsrDownloader.downloadFile(
        url,
        dest,
        gz.length,
        null,
        "f".repeat(40),
        true,
        null,
        null));

    assertFalse(dest.exists());
    assertFalse(TinyAsrDownloader.partFileFor(dest).exists());
  }

  @Test
  void rejectsWrongByteSizeAndDeletesPartFile(@TempDir File dir) throws Exception {
    byte[] gz = gzip("valid-data".getBytes(StandardCharsets.UTF_8));
    String url = startServer(gz, null);
    File dest = new File(dir, "bad-size.tzf");

    assertThrows(IOException.class, () -> TinyAsrDownloader.downloadFile(
        url,
        dest,
        gz.length + 10,
        null,
        null,
        true,
        null,
        null));

    assertFalse(dest.exists());
    assertFalse(TinyAsrDownloader.partFileFor(dest).exists());
  }

  @Test
  void resumesPartialDownloadWithRangeHeader(@TempDir File dir) throws Exception {
    byte[] raw = "resumed-tinyasr-payload-content".getBytes(StandardCharsets.UTF_8);
    byte[] gz = gzip(raw);
    AtomicBoolean rangeSeen = new AtomicBoolean(false);
    String url = startServer(gz, rangeSeen);
    File dest = new File(dir, "resume.tzf");
    File part = TinyAsrDownloader.partFileFor(dest);

    int split = gz.length / 2;
    Files.write(part.toPath(), Arrays.copyOfRange(gz, 0, split));

    TinyAsrDownloader.downloadFile(
        url,
        dest,
        gz.length,
        sha256(gz),
        gitBlobSha1(gz),
        true,
        null,
        null);

    assertTrue(rangeSeen.get());
    assertArrayEquals(raw, Files.readAllBytes(dest.toPath()));
    assertFalse(part.exists());
  }

  @Test
  void respectsCancelFlag(@TempDir File dir) throws Exception {
    byte[] gz = gzip("cancel-me".getBytes(StandardCharsets.UTF_8));
    String url = startServer(gz, null);
    File dest = new File(dir, "cancelled.tzf");
    AtomicBoolean cancel = new AtomicBoolean(true);

    assertThrows(CancellationException.class, () -> TinyAsrDownloader.downloadFile(
        url,
        dest,
        gz.length,
        null,
        null,
        true,
        null,
        cancel));

    assertFalse(dest.exists());
  }

  @Test
  void sha256HexMatchesExpected() throws Exception {
    File tmp = File.createTempFile("tinyasr-hash", ".bin");
    try {
      byte[] data = "abc".getBytes(StandardCharsets.UTF_8);
      Files.write(tmp.toPath(), data);
      assertEquals(
          "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
          TinyAsrDownloader.sha256Hex(tmp));
    } finally {
      //noinspection ResultOfMethodCallIgnored
      tmp.delete();
    }
  }
}
