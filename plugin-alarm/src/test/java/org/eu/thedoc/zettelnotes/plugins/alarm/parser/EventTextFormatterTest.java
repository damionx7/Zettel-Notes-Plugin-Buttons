package org.eu.thedoc.zettelnotes.plugins.alarm.parser;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class EventTextFormatterTest {

  @Test
  void formatsHeaders() {
    Assertions.assertEquals(
        "[scheduled]: <2026-12-25>",
        EventTextFormatter.formatScheduledHeader("2026-12-25", null, null));
    Assertions.assertEquals(
        "[scheduled]: <2026-12-25 22:00 +1w>",
        EventTextFormatter.formatScheduledHeader("2026-12-25", "22:00", ".+1w"));
  }

  @Test
  void commentsAndChecksBothDashAndStarTasks() {
    Assertions.assertEquals(
        "%%[scheduled]: <2026-12-25 22:00>%%\nChemistry class",
        EventTextFormatter.commentOut("[scheduled]: <2026-12-25 22:00>\nChemistry class"));
    Assertions.assertEquals(
        "%%[scheduled]: <2026-12-25>%%",
        EventTextFormatter.commentOut("[scheduled]: <2026-12-25>"));
    Assertions.assertEquals(
        "%%[scheduled]: <2026-12-25 22:00>%%\n- [x] Submit lab",
        EventTextFormatter.markTaskDone("[scheduled]: <2026-12-25 22:00>\n- [ ] Submit lab"));
    Assertions.assertEquals(
        "%%[scheduled]: <2026-12-25 22:00>%%\n* [x] Submit lab",
        EventTextFormatter.markTaskDone("[scheduled]: <2026-12-25 22:00>\n* [ ] Submit lab"));
    Assertions.assertEquals(
        "Call mom %%[scheduled]: <2026-12-26>%%",
        EventTextFormatter.commentOut("Call mom [scheduled]: <2026-12-26>"));
    Assertions.assertEquals(
        "- [x] Chemistry class %%[scheduled]: <2026-12-25 22:00>%%",
        EventTextFormatter.markTaskDone("- [ ] Chemistry class [scheduled]: <2026-12-25 22:00>"));
  }

  @Test
  void stripsScheduledTag() {
    Assertions.assertEquals("", EventTextFormatter.stripScheduledTag("[scheduled]: <2026-12-24>"));
    Assertions.assertEquals("Chemistry class", EventTextFormatter.stripScheduledTag("Chemistry class [scheduled]: <2026-12-25 22:00>"));
  }
}
