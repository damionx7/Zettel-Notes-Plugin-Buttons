import java.util.List;
import org.eu.thedoc.zettelnotes.plugins.alarm.database.AlarmModel;
import org.eu.thedoc.zettelnotes.plugins.alarm.utils.RegexHelper;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class RegexHelperTest {

  @Test
  public void getModelsTest() {
    List<AlarmModel> models = RegexHelper.parse("App Folder", "/index.md", "", "[scheduled]: <2023-09-01 09:12 +1w>\nThis is text.");
    Assertions.assertEquals(1, models.size());
    Assertions.assertEquals("[scheduled]: <2023-09-01 09:12 +1w>\nThis is text.", models.get(0).getText());
    Assertions.assertEquals("This is text.", models.get(0).getDisplayText());
    Assertions.assertEquals("+1w", models.get(0).getRecurrence());
    Assertions.assertEquals(20230901, models.get(0).getEventDate());
    Assertions.assertEquals(9 * 60 + 12, models.get(0).getMinuteOfDay());
    Assertions.assertFalse(models.get(0).isAllDay());
  }

  @Test
  public void allDayEventTest() {
    List<AlarmModel> models = RegexHelper.parse("Personal", "Holidays.md", "content://1", "[scheduled]: <2026-12-25>\nChristmas");
    Assertions.assertEquals(1, models.size());
    Assertions.assertTrue(models.get(0).isAllDay());
    Assertions.assertEquals(-1, models.get(0).getMinuteOfDay());
    Assertions.assertEquals(20261225, models.get(0).getEventDate());
    Assertions.assertEquals("Christmas", models.get(0).getDisplayText());
  }
}
