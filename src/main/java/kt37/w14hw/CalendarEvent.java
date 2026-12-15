package kt37.w14hw;

import java.time.LocalDate;
import java.util.UUID;

/** 一筆行程(不可變)。可設定「每週重複」,重複行程從起始日期起每週同一天出現。 */
public final class CalendarEvent {

    private final String id;
    private final String title;
    private final EventType type;
    private final LocalDate date;
    private final int startMin;
    private final int endMin;
    private final boolean weekly;

    public CalendarEvent(String id, String title, EventType type, LocalDate date,
            int startMin, int endMin, boolean weekly) {
        this.id = (id == null || id.isEmpty()) ? UUID.randomUUID().toString() : id;
        this.title = title;
        this.type = type;
        this.date = date;
        this.startMin = startMin;
        this.endMin = endMin;
        this.weekly = weekly;
    }

    public String getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public EventType getType() {
        return type;
    }

    public LocalDate getDate() {
        return date;
    }

    public int getStartMin() {
        return startMin;
    }

    public int getEndMin() {
        return endMin;
    }

    public boolean isWeekly() {
        return weekly;
    }

    /** 這筆行程是否出現在指定日期。 */
    public boolean occursOn(LocalDate d) {
        if (d.equals(date)) {
            return true;
        }
        return weekly && d.isAfter(date) && d.getDayOfWeek() == date.getDayOfWeek();
    }

    public String toLine() {
        return String.join("\t", id, clean(title), type.name(), date.toString(),
                String.valueOf(startMin), String.valueOf(endMin), String.valueOf(weekly));
    }

    /** 解析 toLine() 產生的文字,格式錯誤時回傳 null。 */
    public static CalendarEvent fromLine(String line) {
        try {
            String[] p = line.split("\t", -1);
            if (p.length < 7) {
                return null;
            }
            return new CalendarEvent(p[0], p[1], EventType.valueOf(p[2]), LocalDate.parse(p[3]),
                    Integer.parseInt(p[4]), Integer.parseInt(p[5]), Boolean.parseBoolean(p[6]));
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private static String clean(String s) {
        return s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ');
    }
}
