package org.eu.thedoc.zettelnotes.buttons.chat;

import android.content.Context;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.eu.thedoc.zettelnotes.plugins.base.utils.AppExecutor;

/**
 * Saved chats, one encrypted file each. Works in the background and reports on the main thread.
 */
public class ChatStore {

  private static final String TAG = "ChatStore";
  private static final String FOLDER = "chats";
  //one thread, so that saves and deletes of the same chat run in the order they were asked for
  private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

  private final AppExecutor mAppExecutor = AppExecutor.getInstance();
  private final File mFolder;

  public ChatStore(@NonNull Context context) {
    mFolder = new File(SecretStore.getFolder(context), FOLDER);
  }

  public void save(@NonNull Chat chat) {
    File file = getFile(chat.getId());
    //taken now: the chat goes on changing on the main thread
    String json = chat.toJson();
    EXECUTOR.execute(() -> {
      try {
        mFolder.mkdirs();
        SecretStore.write(file, json);
      } catch (Exception e) {
        Log.w(TAG, "Chat was not saved", e);
      }
    });
  }

  public void delete(@NonNull String id) {
    File file = getFile(id);
    EXECUTOR.execute(() -> file.delete());
  }

  public void deleteAll() {
    EXECUTOR.execute(() -> {
      for (File file : getFiles()) {
        file.delete();
      }
    });
  }

  /**
   * Reports the chat that changed last, or null.
   */
  public void loadLatest(@NonNull Listener<Chat> listener) {
    EXECUTOR.execute(() -> {
      Chat latest = null;
      for (File file : getFiles()) {
        latest = read(file);
        if (latest != null) {
          break;
        }
      }
      Chat result = latest;
      mAppExecutor.mainThread().execute(() -> listener.onLoaded(result));
    });
  }

  /**
   * Reports all chats, the one that changed last first.
   */
  public void loadAll(@NonNull Listener<List<Chat>> listener) {
    EXECUTOR.execute(() -> {
      List<Chat> chats = new ArrayList<>();
      for (File file : getFiles()) {
        Chat chat = read(file);
        if (chat != null) {
          chats.add(chat);
        }
      }
      mAppExecutor.mainThread().execute(() -> listener.onLoaded(chats));
    });
  }

  private File getFile(String id) {
    return new File(mFolder, id);
  }

  private List<File> getFiles() {
    File[] files = mFolder.listFiles();
    if (files == null) {
      return new ArrayList<>();
    }
    List<File> list = new ArrayList<>(Arrays.asList(files));
    list.sort(Comparator.comparingLong(File::lastModified).reversed());
    return list;
  }

  @Nullable
  private static Chat read(File file) {
    try {
      Chat chat = Chat.fromJson(SecretStore.read(file));
      return chat == null || chat.getMessages().isEmpty() ? null : chat;
    } catch (Exception e) {
      Log.w(TAG, "Chat can't be read", e);
      return null;
    }
  }

  public interface Listener<T> {

    void onLoaded(T result);
  }
}
