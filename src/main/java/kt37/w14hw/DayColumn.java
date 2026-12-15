package kt37.w14hw;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.shape.Line;

/** 週行事曆中的「一天」:24 小時的時間軸,上面疊著行程方塊與建議睡眠時段。 */
public class DayColumn extends Pane {

    private final List<Line> hourLines = new ArrayList<>();
    private final List<Region> sleepShades = new ArrayList<>();
    private final List<int[]> sleepRanges = new ArrayList<>();
    private final List<Label> eventBoxes = new ArrayList<>();
    private final List<CalendarModel.Segment> events;
    private final int[] lane;
    private final int[] laneCount;

    /**
     * @param date 這一欄的日期
     * @param today 是否為今天(淡黃底色)
     * @param events 這天的行程(需已依開始時間排序)
     * @param sleepRanges 建議睡眠時段,每筆為 {起始分鐘, 結束分鐘}
     * @param onEdit 點擊行程方塊時呼叫
     * @param onEmptyClick 點擊空白處時呼叫,參數為日期與點擊位置對應的分鐘數
     */
    public DayColumn(LocalDate date, boolean today, List<CalendarModel.Segment> events, List<int[]> sleepRanges,
            Consumer<CalendarEvent> onEdit, BiConsumer<LocalDate, Integer> onEmptyClick) {
        this.events = events;
        double dayHeight = 24 * SleepCalculator.HOUR_H;
        setMinSize(60, dayHeight);
        setPrefHeight(dayHeight);
        setMaxHeight(dayHeight);
        setStyle("-fx-background-color: " + (today ? "#FFFBEB" : "white")
                + "; -fx-border-color: #E5E7EB; -fx-border-width: 0 0 0 1;");

        for (int[] r : sleepRanges) {
            Region shade = new Region();
            shade.setStyle("-fx-background-color: rgba(99,102,241,0.13);");
            shade.setManaged(false);
            shade.setMouseTransparent(true);
            this.sleepRanges.add(r);
            sleepShades.add(shade);
            getChildren().add(shade);
        }
        for (int h = 0; h <= 24; h++) {
            Line line = new Line();
            line.setStartX(0);
            line.setStartY(h * SleepCalculator.HOUR_H);
            line.setEndY(h * SleepCalculator.HOUR_H);
            line.setStroke(javafx.scene.paint.Color.web("#E5E7EB"));
            line.setManaged(false);
            line.setMouseTransparent(true);
            hourLines.add(line);
            getChildren().add(line);
        }

        // 重疊行程分成並排的幾條「車道」
        lane = new int[events.size()];
        laneCount = new int[events.size()];
        assignLanes();

        for (CalendarModel.Segment seg : events) {
            CalendarEvent ev = seg.event;
            Label box = new Label();
            EventType t = ev.getType();
            box.setStyle("-fx-background-color: " + t.background() + "; -fx-border-color: " + t.color()
                    + "; -fx-border-width: 0 0 0 4; -fx-padding: 2 4 2 6; -fx-text-fill: #1F2937;"
                    + " -fx-font-size: 12px; -fx-background-radius: 4; -fx-border-radius: 4;");
            box.setAlignment(Pos.TOP_LEFT);
            box.setWrapText(true);
            box.setManaged(false);
            box.setCursor(Cursor.HAND);
            String time = TimeUtil.clock(ev.getStartMin()) + "–" + TimeUtil.endClock(ev.getEndMin());
            Tooltip.install(box, new Tooltip(t.label() + "|" + ev.getTitle() + "\n" + time
                    + (ev.isWeekly() ? "\n每週重複" : "")));
            box.setOnMouseClicked(e -> {
                e.consume();
                onEdit.accept(ev);
            });
            eventBoxes.add(box);
            getChildren().add(box);
        }

        setOnMouseClicked(e -> {
            int minute = (int) (e.getY() / SleepCalculator.HOUR_H * 2) * 30;
            onEmptyClick.accept(date, Math.max(0, Math.min(minute, 1380)));
        });
    }

    private void assignLanes() {
        List<Integer> laneEnds = new ArrayList<>();
        int clusterStart = 0;
        int clusterEnd = -1;
        for (int i = 0; i < events.size(); i++) {
            CalendarModel.Segment ev = events.get(i);
            if (ev.from >= clusterEnd) {
                finishCluster(clusterStart, i, laneEnds.size());
                clusterStart = i;
                laneEnds.clear();
                clusterEnd = ev.to;
            } else {
                clusterEnd = Math.max(clusterEnd, ev.to);
            }
            int l = 0;
            while (l < laneEnds.size() && laneEnds.get(l) > ev.from) {
                l++;
            }
            if (l == laneEnds.size()) {
                laneEnds.add(ev.to);
            } else {
                laneEnds.set(l, ev.to);
            }
            lane[i] = l;
        }
        finishCluster(clusterStart, events.size(), laneEnds.size());
    }

    private void finishCluster(int from, int to, int lanes) {
        for (int i = from; i < to; i++) {
            laneCount[i] = lanes;
        }
    }

    @Override
    protected void layoutChildren() {
        double w = getWidth();
        double hh = SleepCalculator.HOUR_H;
        for (Line line : hourLines) {
            line.setEndX(w);
        }
        for (int i = 0; i < sleepShades.size(); i++) {
            int[] r = sleepRanges.get(i);
            sleepShades.get(i).resizeRelocate(0, r[0] / 60.0 * hh, w, (r[1] - r[0]) / 60.0 * hh);
        }
        for (int i = 0; i < eventBoxes.size(); i++) {
            CalendarModel.Segment seg = events.get(i);
            CalendarEvent ev = seg.event;
            Label box = eventBoxes.get(i);
            double y = seg.from / 60.0 * hh + 1;
            double h = Math.max(16, (seg.to - seg.from) / 60.0 * hh - 2);
            int lanes = Math.max(1, laneCount[i]);
            double laneW = (w - 4) / lanes;
            String time = TimeUtil.clock(ev.getStartMin()) + "–" + TimeUtil.endClock(ev.getEndMin());
            String title = (seg.from != ev.getStartMin() ? "(續)" : "") + ev.getTitle();
            box.setText(h >= 38 ? title + "\n" + time : title + " " + time);
            box.resizeRelocate(2 + lane[i] * laneW, y, laneW - 2, h);
        }
    }
}
