package kt37.w14hw;

import java.nio.file.Paths;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.Spinner;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

/**
 * 週行事曆 + 睡眠建議(主視窗)。
 *
 * 左邊是週行事曆:點空白處或按「新增行程」可新增上班/上課/娛樂時間,點行程可編輯或刪除。
 * 右邊是睡眠建議:依每天的行程算出每晚建議的就寢與起床時間,並在行事曆上用淡紫色標出建議睡眠時段。
 */
public class SleepCalculator extends Application {

    /** 行事曆上每小時的高度(像素)。 */
    static final double HOUR_H = 40;
    private static final double TIME_COL_W = 54;

    private CalendarModel model;
    private LocalDate weekStart;
    private Stage stage;

    private final GridPane headerGrid = new GridPane();
    private final GridPane bodyGrid = new GridPane();
    private ScrollPane scroll;
    private final Label weekLabel = new Label();

    private final VBox adviceList = new VBox(8);
    private Spinner<Double> targetSpinner;
    private Spinner<Integer> prepSpinner;
    private Spinner<Integer> windSpinner;
    private ComboBox<String> wakeBox;

    @Override
    public void start(Stage primaryStage) {
        this.stage = primaryStage;
        model = new CalendarModel(Paths.get(System.getProperty("user.home"), "W14HW-calendar.tsv"));
        boolean existed = model.load();
        if (!existed) {
            addSampleEvents();
        }
        weekStart = mondayOf(LocalDate.now());

        BorderPane root = new BorderPane();
        root.setStyle("-fx-font-size: 13px;");
        root.setTop(buildToolbar());
        root.setCenter(buildCalendar());
        root.setRight(buildAdvicePanel());

        refresh();

        Scene scene = new Scene(root, 1260, 800);
        primaryStage.setTitle("週行事曆與睡眠建議");
        primaryStage.setScene(scene);
        primaryStage.setMinWidth(980);
        primaryStage.setMinHeight(560);
        primaryStage.show();

        Platform.runLater(() -> {
            scroll.applyCss();
            scroll.layout();
            // 讓表頭的右邊界跟捲軸寬度一樣,星期欄位才會對齊
            Node vb = scroll.lookup(".scroll-bar:vertical");
            if (vb instanceof ScrollBar) {
                ScrollBar bar = (ScrollBar) vb;
                headerGrid.setPadding(new Insets(0, bar.getWidth(), 0, 0));
                bar.widthProperty().addListener((obs, o, n)
                        -> headerGrid.setPadding(new Insets(0, n.doubleValue(), 0, 0)));
            }
            scrollToMorning();
        });
    }

    // ---------------------------------------------------------------- 版面

    private Node buildToolbar() {
        Button addBtn = new Button("＋ 新增行程");
        addBtn.setStyle("-fx-background-color: #2563EB; -fx-text-fill: white; -fx-font-weight: bold;");
        addBtn.setOnAction(e -> {
            LocalDate today = LocalDate.now();
            LocalDate d = (!today.isBefore(weekStart) && today.isBefore(weekStart.plusDays(7))) ? today : weekStart;
            openDialog(null, d, 9 * 60);
        });

        Button prev = new Button("◀ 上一週");
        prev.setOnAction(e -> {
            weekStart = weekStart.minusWeeks(1);
            refresh();
        });
        Button todayBtn = new Button("本週");
        todayBtn.setOnAction(e -> {
            weekStart = mondayOf(LocalDate.now());
            refresh();
        });
        Button next = new Button("下一週 ▶");
        next.setOnAction(e -> {
            weekStart = weekStart.plusWeeks(1);
            refresh();
        });

        weekLabel.setStyle("-fx-font-size: 16px; -fx-font-weight: bold;");

        Button clearBtn = new Button("清除全部行程");
        clearBtn.setOnAction(e -> {
            ButtonType yes = new ButtonType("清除", javafx.scene.control.ButtonBar.ButtonData.OK_DONE);
            ButtonType no = new ButtonType("取消", javafx.scene.control.ButtonBar.ButtonData.CANCEL_CLOSE);
            Alert a = new Alert(Alert.AlertType.CONFIRMATION, "確定要刪除所有行程嗎?此動作無法復原。", yes, no);
            a.initOwner(stage);
            a.setHeaderText(null);
            Optional<ButtonType> r = a.showAndWait();
            if (r.isPresent() && r.get() == yes) {
                model.clear();
                model.save();
                refresh();
            }
        });

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox legend = new HBox(12);
        legend.setAlignment(Pos.CENTER);
        for (EventType t : EventType.values()) {
            Region dot = new Region();
            dot.setMinSize(12, 12);
            dot.setMaxSize(12, 12);
            dot.setStyle("-fx-background-color: " + t.color() + "; -fx-background-radius: 3;");
            Label l = new Label(t.label());
            HBox item = new HBox(4, dot, l);
            item.setAlignment(Pos.CENTER);
            legend.getChildren().add(item);
        }
        Region sleepDot = new Region();
        sleepDot.setMinSize(12, 12);
        sleepDot.setMaxSize(12, 12);
        sleepDot.setStyle("-fx-background-color: rgba(99,102,241,0.35); -fx-background-radius: 3;");
        HBox sleepItem = new HBox(4, sleepDot, new Label("建議睡眠"));
        sleepItem.setAlignment(Pos.CENTER);
        legend.getChildren().add(sleepItem);

        HBox bar = new HBox(8, addBtn, new Separator(javafx.geometry.Orientation.VERTICAL),
                prev, todayBtn, next, weekLabel, spacer, legend, clearBtn);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(10, 12, 10, 12));
        bar.setStyle("-fx-border-color: #E5E7EB; -fx-border-width: 0 0 1 0;");
        HBox.setMargin(weekLabel, new Insets(0, 0, 0, 10));
        HBox.setMargin(clearBtn, new Insets(0, 0, 0, 10));
        return bar;
    }

    private Node buildCalendar() {
        applyColumns(headerGrid);
        applyColumns(bodyGrid);
        headerGrid.setStyle("-fx-background-color: #F9FAFB; -fx-border-color: #E5E7EB; -fx-border-width: 0 0 1 0;");

        scroll = new ScrollPane(bodyGrid);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.ALWAYS);
        scroll.setStyle("-fx-background-color: white; -fx-background: white;");

        VBox box = new VBox(headerGrid, scroll);
        VBox.setVgrow(scroll, Priority.ALWAYS);
        return box;
    }

    private static void applyColumns(GridPane g) {
        g.getColumnConstraints().clear();
        ColumnConstraints time = new ColumnConstraints(TIME_COL_W);
        g.getColumnConstraints().add(time);
        for (int i = 0; i < 7; i++) {
            ColumnConstraints c = new ColumnConstraints();
            c.setMinWidth(60);
            c.setPrefWidth(120);
            c.setHgrow(Priority.ALWAYS);
            g.getColumnConstraints().add(c);
        }
    }

    private Node buildAdvicePanel() {
        Label title = new Label("睡眠建議");
        title.setStyle("-fx-font-size: 18px; -fx-font-weight: bold;");

        targetSpinner = new Spinner<>(5.0, 10.0, 8.0, 0.5);
        targetSpinner.setEditable(false);
        targetSpinner.setPrefWidth(90);
        prepSpinner = new Spinner<>(0, 180, 60, 15);
        prepSpinner.setEditable(false);
        prepSpinner.setPrefWidth(90);
        windSpinner = new Spinner<>(0, 240, SleepAdvisor.DEFAULT_WIND_DOWN_MIN, 15);
        windSpinner.setEditable(false);
        windSpinner.setPrefWidth(90);
        List<String> wakeItems = new ArrayList<>();
        for (int m = 5 * 60; m <= 10 * 60; m += 30) {
            wakeItems.add(TimeUtil.clock(m));
        }
        wakeBox = new ComboBox<>(FXCollections.observableArrayList(wakeItems));
        wakeBox.setValue("07:30");

        targetSpinner.valueProperty().addListener((obs, o, n) -> refresh());
        prepSpinner.valueProperty().addListener((obs, o, n) -> refresh());
        windSpinner.valueProperty().addListener((obs, o, n) -> refresh());
        wakeBox.valueProperty().addListener((obs, o, n) -> refresh());

        GridPane settings = new GridPane();
        settings.setHgap(10);
        settings.setVgap(8);
        settings.addRow(0, new Label("目標睡眠(小時)"), targetSpinner);
        settings.addRow(1, new Label("上班上課前準備(分鐘)"), prepSpinner);
        settings.addRow(2, new Label("行程後通勤盥洗(分鐘)"), windSpinner);
        settings.addRow(3, new Label("平常起床時間"), wakeBox);

        Label hint = new Label("規則:每個行程結束後要留通勤盥洗時間才能睡,上班上課前要留準備時間;"
                + "睡眠不限在晚上(夜班後會排在白天),睡不夠時會在其他空檔排午休補眠。");
        hint.setWrapText(true);
        hint.setStyle("-fx-text-fill: #6B7280; -fx-font-size: 11.5px;");

        VBox content = new VBox(12, title, settings, hint, new Separator(), adviceList);
        content.setPadding(new Insets(14));

        ScrollPane sp = new ScrollPane(content);
        sp.setFitToWidth(true);
        sp.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        sp.setPrefWidth(360);
        sp.setMinWidth(360);
        sp.setStyle("-fx-background-color: #F9FAFB; -fx-background: #F9FAFB; "
                + "-fx-border-color: #E5E7EB; -fx-border-width: 0 0 0 1;");
        return sp;
    }

    // ---------------------------------------------------------------- 更新畫面

    private void refresh() {
        if (wakeBox == null || wakeBox.getValue() == null) {
            return;
        }
        int targetMin = (int) Math.round(targetSpinner.getValue() * 60);
        int prepMin = prepSpinner.getValue();
        int windMin = windSpinner.getValue();
        int wakeMin = TimeUtil.parseClock(wakeBox.getValue());

        SleepAdvisor.Result plan = SleepAdvisor.plan(model, weekStart, targetMin, prepMin, windMin, wakeMin);

        weekLabel.setText(weekStart.getMonthValue() + "/" + weekStart.getDayOfMonth() + " – "
                + weekStart.plusDays(6).getMonthValue() + "/" + weekStart.plusDays(6).getDayOfMonth()
                + "  (" + weekStart.getYear() + ")");

        buildHeader();
        buildBody(plan.blocks);
        buildAdvice(plan.days, targetMin);
    }

    private void buildHeader() {
        headerGrid.getChildren().clear();
        Label corner = new Label();
        corner.setMinHeight(46);
        headerGrid.add(corner, 0, 0);
        LocalDate today = LocalDate.now();
        for (int i = 0; i < 7; i++) {
            LocalDate d = weekStart.plusDays(i);
            boolean isToday = d.equals(today);
            Label name = new Label(TimeUtil.dayName(d));
            name.setStyle("-fx-font-weight: bold; -fx-text-fill: " + (isToday ? "#2563EB" : "#111827") + ";");
            Label date = new Label(d.getMonthValue() + "/" + d.getDayOfMonth());
            date.setStyle("-fx-text-fill: " + (isToday ? "#2563EB" : "#6B7280") + ";");
            VBox cell = new VBox(2, name, date);
            cell.setAlignment(Pos.CENTER);
            cell.setMinHeight(46);
            cell.setMaxWidth(Double.MAX_VALUE);
            cell.setStyle(isToday ? "-fx-background-color: #DBEAFE;" : "");
            headerGrid.add(cell, i + 1, 0);
        }
    }

    private void buildBody(List<SleepAdvisor.Block> sleepBlocks) {
        bodyGrid.getChildren().clear();

        Pane timePane = new Pane();
        timePane.setMinSize(TIME_COL_W, 24 * HOUR_H);
        timePane.setPrefSize(TIME_COL_W, 24 * HOUR_H);
        for (int h = 0; h < 24; h++) {
            Label l = new Label(TimeUtil.clock(h * 60));
            l.setPrefWidth(TIME_COL_W - 6);
            l.setAlignment(Pos.CENTER_RIGHT);
            l.setStyle("-fx-text-fill: #6B7280; -fx-font-size: 11px;");
            l.setLayoutY(Math.max(0, h * HOUR_H - 8));
            timePane.getChildren().add(l);
        }
        bodyGrid.add(timePane, 0, 0);

        LocalDate today = LocalDate.now();
        for (int i = 0; i < 7; i++) {
            LocalDate d = weekStart.plusDays(i);
            List<int[]> sleep = new ArrayList<>();
            int dayStart = i * 1440;
            for (SleepAdvisor.Block blk : sleepBlocks) {
                int from = Math.max(blk.startAbs, dayStart) - dayStart;
                int to = Math.min(blk.endAbs, dayStart + 1440) - dayStart;
                if (to > from) {
                    sleep.add(new int[]{from, to});
                }
            }

            DayColumn col = new DayColumn(d, d.equals(today), model.segmentsOn(d), sleep,
                    ev -> openDialog(ev, ev.getDate(), ev.getStartMin()),
                    (date, minute) -> openDialog(null, date, minute));
            bodyGrid.add(col, i + 1, 0);
        }
    }

    private void buildAdvice(List<SleepAdvisor.DayPlan> week, int targetMin) {
        adviceList.getChildren().clear();

        Label caption = new Label("依「醒來那天」列出。綠色達標、橘色略少、紅色嚴重不足。");
        caption.setWrapText(true);
        caption.setStyle("-fx-text-fill: #6B7280; -fx-font-size: 11.5px;");
        adviceList.getChildren().add(caption);

        for (SleepAdvisor.DayPlan p : week) {
            String color = p.level == SleepAdvisor.Level.GOOD ? "#059669"
                    : p.level == SleepAdvisor.Level.WARN ? "#D97706" : "#DC2626";
            Label day = new Label(TimeUtil.dayName(p.date) + " " + p.date.getMonthValue() + "/"
                    + p.date.getDayOfMonth());
            day.setStyle("-fx-font-weight: bold;");
            Region sp = new Region();
            HBox.setHgrow(sp, Priority.ALWAYS);
            Label total = new Label("共 " + TimeUtil.duration(p.totalMin));
            total.setStyle("-fx-text-fill: " + color + "; -fx-font-weight: bold;");
            HBox head = new HBox(day, sp, total);

            VBox card = new VBox(4, head);
            for (SleepAdvisor.Block b : p.blocks) {
                Label l = new Label((b.nap ? "午休  " : b.recovery ? "補眠  " : "睡眠  ") + SleepAdvisor.describe(b, p.dayIndex)
                        + "(" + TimeUtil.duration(b.length()) + ")");
                card.getChildren().add(l);
            }
            Label note = new Label(p.note);
            note.setWrapText(true);
            note.setStyle("-fx-text-fill: #6B7280; -fx-font-size: 11.5px;");
            card.getChildren().add(note);
            card.setStyle("-fx-background-color: white; -fx-border-color: #E5E7EB; -fx-border-radius: 6;"
                    + " -fx-background-radius: 6; -fx-padding: 8 10 8 10; -fx-border-width: 1 1 1 4;"
                    + " -fx-border-color: #E5E7EB #E5E7EB #E5E7EB " + color + ";");
            adviceList.getChildren().add(card);
        }

        Label summary = new Label(SleepAdvisor.summarize(week, targetMin));
        summary.setWrapText(true);
        summary.setMaxWidth(Double.MAX_VALUE);
        summary.setStyle("-fx-background-color: #EEF2FF; -fx-background-radius: 6; -fx-padding: 10;");
        adviceList.getChildren().add(summary);
    }

    // ---------------------------------------------------------------- 其他

    private void openDialog(CalendarEvent existing, LocalDate date, int startMin) {
        EventDialog.show(stage, model, existing, date, startMin, this::refresh);
    }

    private void scrollToMorning() {
        double content = 24 * HOUR_H;
        double viewport = scroll.getViewportBounds().getHeight();
        double range = content - viewport;
        if (range > 0) {
            scroll.setVvalue(Math.min(1.0, (7 * HOUR_H) / range));
        }
    }

    private static LocalDate mondayOf(LocalDate d) {
        return d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    /** 第一次執行時放幾筆範例,方便看到畫面效果(可按「清除全部行程」刪除)。 */
    private void addSampleEvents() {
        LocalDate mon = mondayOf(LocalDate.now());
        model.add(new CalendarEvent(null, "程式設計", EventType.SCHOOL, mon, 9 * 60, 12 * 60, true));
        model.add(new CalendarEvent(null, "資料結構", EventType.SCHOOL, mon.plusDays(1), 13 * 60, 17 * 60, true));
        model.add(new CalendarEvent(null, "餐廳打工", EventType.WORK, mon.plusDays(2), 17 * 60, 22 * 60, true));
        model.add(new CalendarEvent(null, "英文課", EventType.SCHOOL, mon.plusDays(3), 8 * 60, 10 * 60, true));
        model.add(new CalendarEvent(null, "看電影", EventType.LEISURE, mon.plusDays(4), 20 * 60, 23 * 60 + 30, true));
        model.add(new CalendarEvent(null, "咖啡廳上班", EventType.WORK, mon.plusDays(5), 10 * 60, 18 * 60, true));
        model.add(new CalendarEvent(null, "打球", EventType.LEISURE, mon.plusDays(6), 14 * 60, 17 * 60, true));
        model.save();
    }

    /**
     * @param args the command line arguments
     */
    public static void main(String[] args) {
        launch(args);
    }
}
