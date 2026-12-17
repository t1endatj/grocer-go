package com.example.grocergo.service;

import com.example.grocergo.data.RemoteActions;
import java.io.IOException;
import java.util.Set;

/** Images live in PostgreSQL and are fetched with the user's API session. */
public final class ServerImageStorageProvider implements ImageStorageProvider {
  public String providerId() {
    return "grocergo-server";
  }

  public String store(byte[] bytes, ImageCategory category, String extension) throws IOException {
    return RemoteActions.upload(bytes, category.name());
  }

  public boolean isManaged(String ref) {
    return ref != null && ref.startsWith(RemoteActions.BASE + "/v1/media/");
  }

  public boolean exists(String ref) {
    return isManaged(ref);
  }

  // Deletion is a server retention decision; another device may still reference the image.
  public boolean delete(String ref) {
    return false;
  }

  public int deleteUnreferenced(Set<String> refs, long minAge) {
    return 0;
  }

  public String computeSha256(String ref) {
    return "";
  }
}
