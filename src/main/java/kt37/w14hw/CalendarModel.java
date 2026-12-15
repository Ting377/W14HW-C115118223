package kt37.w14hw;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** 行程資料,並負責存檔/讀檔(純文字,UTF-8,以 Tab 分隔)。 */
public class CalendarModel {

    private final List<CalendarEvent> events = new ArrayList<>();
    private final Path file;

    public CalendarModel(Path file) {
        this.file = file;
    }

    /** 讀取存檔。回傳存檔是否存在(第一次執行時為 false)。 */
    public boolean load() {
        events.clear();
        if (file == null || !Files.exists(file)) {
            return false;
        }
        try {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                if (line.isBlank()) {
                    continue;
                }
                CalendarEvent e = CalendarEvent.fromLine(line);
                if (e != null) {
                    events.add(e);
                }
            }
        } catch (IOException ex) {
            System.err.println("讀取行程失敗:" + ex.getMessage());
        }
        return true;
    }

    public void save() {
        if (file == null) {
            return;
        }
        List<String> lines = new ArrayList<>();
        for (CalendarEvent e : events) {
            lines.add(e.toLine());
        }
        try {
            Files.write(file, lines, StandardCharsets.UTF_8);
        } catch (IOException ex) {
            System.err.println("儲存行程失敗:" + ex.getMessage());
        }
    }

    public void add(CalendarEvent e) {
        events.add(e);
    }

    public void remove(CalendarEvent e) {
        events.removeIf(x -> x.getId().equals(e.getId()));
    }

    public void clear() {
        events.clear();
    }

    public int size() {
        return events.size();
    }

    /** 指定日期的所有行程(含每週重複),依開始時間排序。 */
    public List<CalendarEvent> eventsOn(LocalDate d) {
        List<CalendarEvent> result = new ArrayList<>();
        for (CalendarEvent e : events) {
            if (e.occursOn(d)) {
                result.add(e);
            }
        }
        result.sort(Comparator.comparingInt(CalendarEvent::getStartMin)
                .thenComparingInt(CalendarEvent::getEndMin));
        return result;
    }

    /** 行事曆上某一天要畫的一段行程(跨午夜的行程會被切成兩天各一段)。 */
    public static final class Segment {
        public final CalendarEvent event;
        public final int from;
        public final int to;

        Segment(CalendarEvent event, int from, int to) {
            this.event = event;
            this.from = from;
            this.to = to;
        }
    }

    /** 指定日期要顯示的行程片段,含前一天跨午夜延續過來的部分,依開始時間排序。 */
    public List<Segment> segmentsOn(LocalDate d) {
        List<Segment> result = new ArrayList<>();
        for (CalendarEvent e : eventsOn(d.minusDays(1))) {
            if (e.getEndMin() > 1440) {
                result.add(new Segment(e, 0, e.getEndMin() - 1440));
            }
        }
        for (CalendarEvent e : eventsOn(d)) {
            result.add(new Segment(e, e.getStartMin(), Math.min(e.getEndMin(), 1440)));
        }
        result.sort(Comparator.comparingInt((Segment s) -> s.from).thenComparingInt(s -> s.to));
        return result;
    }

    /** 找出與指定時段重疊的行程(含跨午夜的);end 可大於 1440。excludeId 為編輯中的行程(可為 null)。 */
    public List<CalendarEvent> findOverlaps(LocalDate d, int startMin, int endMin, String excludeId) {
        List<CalendarEvent> result = new ArrayList<>();
        for (int off = -1; off <= 1; off++) {
            for (CalendarEvent e : eventsOn(d.plusDays(off))) {
                if (e.getId().equals(excludeId)) {
                    continue;
                }
                int es = off * 1440 + e.getStartMin();
                int ee = off * 1440 + e.getEndMin();
                if (es < endMin && startMin < ee) {
                    result.add(e);
                }
            }
        }
        return result;
    }
}
