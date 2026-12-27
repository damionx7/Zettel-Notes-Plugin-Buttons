package org.eu.thedoc.zettelnotes.buttons.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ProfileListTest {

  private static final Profile FREE = new Profile(Profile.ID_FREE, "Free AI", ApiUrl.FREE);

  @Test
  void survivesSaving() {
    Profile home = new Profile("Home", "http://192.168.1.5:11434");
    home.setModel("llama3");
    home.setAccepted(true);
    home.setKeySet(true);

    ProfileList list = ProfileList.fromJson(ProfileList.create(FREE, home).toJson());

    assertEquals(2, list.getAll().size());
    Profile selected = list.getSelected();
    assertEquals(home.getId(), selected.getId());
    assertEquals("Home", selected.getName());
    assertEquals("http://192.168.1.5:11434", selected.getUrl());
    assertEquals("llama3", selected.getModel());
    assertTrue(selected.isAccepted());
    assertTrue(selected.isKeySet());
  }

  @Test
  void refusesAnythingElse() {
    assertNull(ProfileList.fromJson(null));
    assertNull(ProfileList.fromJson(""));
    assertNull(ProfileList.fromJson("not json"));
    assertNull(ProfileList.fromJson("{}"));
  }

  @Test
  void deletingTheSelectedProfileSelectsFree() {
    Profile home = new Profile("Home", "http://192.168.1.5:11434");
    ProfileList list = ProfileList.create(FREE, home);

    list.remove(home.getId());

    assertEquals(1, list.getAll().size());
    assertTrue(list.getSelected().isFree());
  }

  @Test
  void freeCannotBeDeleted() {
    ProfileList list = ProfileList.create(FREE, null);
    list.remove(Profile.ID_FREE);
    assertFalse(list.getAll().isEmpty());
  }

  @Test
  void putReplacesById() {
    Profile home = new Profile("Home", "http://192.168.1.5:11434");
    ProfileList list = ProfileList.create(FREE, home);
    home.setName("Work");
    list.put(home);
    assertEquals(2, list.getAll().size());
    assertEquals("Work", list.getSelected().getName());
  }
}
