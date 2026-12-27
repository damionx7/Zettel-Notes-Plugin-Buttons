package org.eu.thedoc.zettelnotes.buttons.chat;

import android.util.Log;
import androidx.annotation.NonNull;
import java.util.List;
import org.eu.thedoc.zettelnotes.plugins.base.utils.AppExecutor;

/**
 * Loads the server's model list in the background and reports on the main thread.
 */
public class ModelLoader {

  private static final String TAG = "ModelLoader";

  private final AppExecutor mAppExecutor = AppExecutor.getInstance();

  public void load(@NonNull ChatClient client, @NonNull Listener listener) {
    mAppExecutor.networkIO().execute(() -> {
      try {
        List<String> models = client.listModels();
        mAppExecutor.mainThread().execute(() -> listener.onModelsLoaded(models));
      } catch (Exception e) {
        Log.w(TAG, "Loading models failed", e);
        String error = e.getMessage() == null ? e.toString() : e.getMessage();
        mAppExecutor.mainThread().execute(() -> listener.onModelsFailed(error));
      }
    });
  }

  public interface Listener {

    void onModelsLoaded(@NonNull List<String> models);

    void onModelsFailed(@NonNull String error);
  }
}
