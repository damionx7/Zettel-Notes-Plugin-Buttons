package org.eu.thedoc.zettelnotes.buttons.chat;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.AtomicFile;
import androidx.annotation.NonNull;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.Key;
import java.security.KeyStore;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Text files encrypted with a key that never leaves this device. Keep them in {@link #getFolder}, which Android
 * leaves out of backups: they could not be read on another device anyway.
 */
public class SecretStore {

  private static final String KEYSTORE = "AndroidKeyStore";
  private static final String KEY_ALIAS = "chat";
  private static final String TRANSFORMATION = "AES/GCM/NoPadding";
  private static final int IV_LENGTH = 12;
  private static final int TAG_BITS = 128;

  @NonNull
  public static File getFolder(@NonNull Context context) {
    return context.getNoBackupFilesDir();
  }

  public static void write(@NonNull File file, @NonNull String text) throws IOException, GeneralSecurityException {
    Cipher cipher = Cipher.getInstance(TRANSFORMATION);
    cipher.init(Cipher.ENCRYPT_MODE, getKey());
    byte[] iv = cipher.getIV();
    byte[] encrypted = cipher.doFinal(text.getBytes(StandardCharsets.UTF_8));

    AtomicFile atomicFile = new AtomicFile(file);
    FileOutputStream stream = atomicFile.startWrite();
    try {
      stream.write(iv);
      stream.write(encrypted);
      atomicFile.finishWrite(stream);
    } catch (IOException e) {
      atomicFile.failWrite(stream);
      throw e;
    }
  }

  @NonNull
  public static String read(@NonNull File file) throws IOException, GeneralSecurityException {
    byte[] bytes = new AtomicFile(file).readFully();
    if (bytes.length <= IV_LENGTH) {
      throw new IOException("File is too short");
    }
    Cipher cipher = Cipher.getInstance(TRANSFORMATION);
    cipher.init(Cipher.DECRYPT_MODE, getKey(), new GCMParameterSpec(TAG_BITS, Arrays.copyOf(bytes, IV_LENGTH)));
    return new String(cipher.doFinal(bytes, IV_LENGTH, bytes.length - IV_LENGTH), StandardCharsets.UTF_8);
  }

  private static synchronized Key getKey() throws IOException, GeneralSecurityException {
    KeyStore keyStore = KeyStore.getInstance(KEYSTORE);
    keyStore.load(null);
    Key key = keyStore.getKey(KEY_ALIAS, null);
    if (key != null) {
      return key;
    }
    KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE);
    generator.init(new KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
        .setKeySize(256)
        .build());
    return generator.generateKey();
  }
}
