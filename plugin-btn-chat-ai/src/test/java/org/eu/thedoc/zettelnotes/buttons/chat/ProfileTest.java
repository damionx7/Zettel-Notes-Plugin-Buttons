package org.eu.thedoc.zettelnotes.buttons.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ProfileTest {

  @Test
  void anotherHostNeedsNewKeyAndAgreement() {
    Profile profile = new Profile("OpenAI", "https://api.openai.com");
    profile.setAccepted(true);

    assertFalse(profile.setUrl("https://api.openai.com/v1"));
    assertTrue(profile.isAccepted());

    assertTrue(profile.setUrl("https://openrouter.ai/api/v1"));
    assertFalse(profile.isAccepted());
  }

  @Test
  void addressThatWasNotValidCountsAsAnotherServer() {
    assertTrue(new Profile("Other", "https://").setUrl("https://"));
  }

  @Test
  void nothingSetMovesToFree() {
    assertNull(Profile.fromOldSettings(false, "", ""));
    assertNull(Profile.fromOldSettings(false, "https://api.openai.com/v1", "gpt-6-luna"));
  }

  @Test
  void savedKeyMovesToOpenAi() {
    Profile profile = Profile.fromOldSettings(true, "", "gpt-6-luna");
    assertEquals("OpenAI", profile.getName());
    assertEquals(ApiUrl.DEFAULT, profile.getUrl());
    assertEquals("gpt-6-luna", profile.getModel());
    assertTrue(profile.isKeySet());
  }

  @Test
  void ownServerMovesWithoutKey() {
    Profile profile = Profile.fromOldSettings(false, "http://192.168.1.5:11434", "");
    assertEquals("192.168.1.5", profile.getName());
    assertEquals("http://192.168.1.5:11434", profile.getUrl());
    assertEquals(ModelList.DEFAULT, profile.getModel());
    assertFalse(profile.isKeySet());
  }

  @Test
  void addressThatIsNotValidIsKept() {
    assertEquals("http://example.com", Profile.fromOldSettings(false, "http://example.com", "").getUrl());
  }

  @Test
  void onlyKnownServersHaveDefaultModel() {
    assertEquals(ModelList.DEFAULT, new Profile("OpenAI", "https://api.openai.com").getModel());
    assertEquals(ModelList.FREE_DEFAULT, new Profile(Profile.ID_FREE, "Free AI", ApiUrl.FREE).getModel());
    assertEquals("", new Profile("Home", "http://192.168.1.5:11434").getModel());
    assertEquals("", new Profile("Other", "").getModel());
  }
}
