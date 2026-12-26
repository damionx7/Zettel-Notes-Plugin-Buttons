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

  @Test
  void reschedulesBlockPreservingContent() {
    Assertions.assertEquals(
        "[scheduled]: <2026-12-27 07:00 +1d>\n## Life Goals",
        EventTextFormatter.rescheduleBlock("[scheduled]: <2026-12-26 07:00 +1d>\n## Life Goals", "2026-12-27", "07:00", "+1d"));
    Assertions.assertEquals(
        "[scheduled]: <2026-12-27 07:00 +1d>\r\n## Life Goals",
        EventTextFormatter.rescheduleBlock("[scheduled]: <2026-12-26 07:00 +1d>\r\n## Life Goals", "2026-12-27", "07:00", "+1d"));
    Assertions.assertEquals(
        "- [ ] Weekly review [scheduled]: <2027-01-02 +1w>",
        EventTextFormatter.rescheduleBlock("- [ ] Weekly review [scheduled]: <2026-12-26 .+1w>", "2027-01-02", null, "+1w"));
  }
}
