package kt37.w14hw;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.stage.Window;

/** 新增/編輯/刪除行程的對話框。 */
final class EventDialog {

    private EventDialog() {
    }

    /**
     * @param existing 要編輯的行程;新增時為 null
     * @param onChange 資料有變動(新增、修改、刪除)後呼叫
     */
    static void show(Window owner, CalendarModel model, CalendarEvent existing,
            LocalDate defaultDate, int defaultStartMin, Runnable onChange) {

        Dialog<ButtonType> dlg = new Dialog<>();
        dlg.initOwner(owner);
        dlg.setTitle(existing == null ? "新增行程" : "編輯行程");
        dlg.setHeaderText(existing == null ? "新增一筆上班、上課或娛樂時間" : "修改或刪除這筆行程");

        ButtonType saveType = new ButtonType("儲存", ButtonData.OK_DONE);
        ButtonType cancelType = new ButtonType("取消", ButtonData.CANCEL_CLOSE);
        ButtonType deleteType = new ButtonType("刪除", ButtonData.LEFT);
        if (existing == null) {
            dlg.getDialogPane().getButtonTypes().addAll(saveType, cancelType);
        } else {
            dlg.getDialogPane().getButtonTypes().addAll(deleteType, saveType, cancelType);
        }

        // 欄位
        TextField titleField = new TextField();
        ComboBox<EventType> typeBox = new ComboBox<>(FXCollections.observableArrayList(EventType.values()));
        DatePicker datePicker = new DatePicker();
        datePicker.setEditable(false);
        ObservableList<String> startItems = FXCollections.observableArrayList();
        for (int m = 0; m < 1440; m += 15) {
            startItems.add(TimeUtil.clock(m));
        }
        ComboBox<String> startBox = new ComboBox<>(startItems);
        ComboBox<String> endBox = new ComboBox<>();
        // 結束時間可以跨到隔天(夜班),最長 16 小時;每次開始時間改變就重建選項
        Runnable rebuildEnd = () -> {
            if (startBox.getValue() == null) {
                return;
            }
            int s0 = TimeUtil.parseClock(startBox.getValue());
            String old = endBox.getValue();
            ObservableList<String> items = FXCollections.observableArrayList();
            for (int m = s0 + 15; m <= s0 + 960; m += 15) {
                items.add(TimeUtil.endClock(m));
            }
            endBox.setItems(items);
            if (old != null && items.contains(old)) {
                endBox.setValue(old);
            } else {
                endBox.setValue(TimeUtil.endClock(s0 + 60));
            }
        };
        startBox.valueProperty().addListener((obs, o, n) -> rebuildEnd.run());
        CheckBox weeklyBox = new CheckBox("每週重複");

        if (existing != null) {
            titleField.setText(existing.getTitle());
            typeBox.setValue(existing.getType());
            datePicker.setValue(existing.getDate());
            startBox.setValue(TimeUtil.clock(existing.getStartMin()));
            endBox.setValue(TimeUtil.endClock(existing.getEndMin()));
            weeklyBox.setSelected(existing.isWeekly());
        } else {
            int start = defaultStartMin;
            typeBox.setValue(EventType.WORK);
            datePicker.setValue(defaultDate);
            startBox.setValue(TimeUtil.clock(start));
        }
        rebuildEnd.run();
        if (existing != null) {
            endBox.setValue(TimeUtil.endClock(existing.getEndMin()));
        }
        titleField.setPromptText(typeBox.getValue().label());
        typeBox.valueProperty().addListener((obs, oldV, newV) -> {
            if (newV != null) {
                titleField.setPromptText(newV.label());
            }
        });

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(10, 10, 0, 10));
        grid.addRow(0, new Label("名稱"), titleField);
        grid.addRow(1, new Label("類型"), typeBox);
        grid.addRow(2, new Label(existing != null && existing.isWeekly() ? "起始日期" : "日期"), datePicker);
        grid.addRow(3, new Label("開始時間"), startBox);
        grid.addRow(4, new Label("結束時間(可跨日)"), endBox);
        grid.add(weeklyBox, 1, 5);
        dlg.getDialogPane().setContent(grid);

        // 儲存前檢查
        Node saveButton = dlg.getDialogPane().lookupButton(saveType);
        saveButton.addEventFilter(ActionEvent.ACTION, ev -> {
            LocalDate date = datePicker.getValue();
            if (date == null || startBox.getValue() == null || endBox.getValue() == null) {
                warn(owner, "請選擇日期與起訖時間。");
                ev.consume();
                return;
            }
            int s = TimeUtil.parseClock(startBox.getValue());
            int e = TimeUtil.parseClock(endBox.getValue());
            if (e <= s) {
                warn(owner, "結束時間必須晚於開始時間。");
                ev.consume();
                return;
            }
            List<CalendarEvent> overlaps = model.findOverlaps(date, s, e,
                    existing == null ? null : existing.getId());
            if (!overlaps.isEmpty()) {
                CalendarEvent o = overlaps.get(0);
                ButtonType yes = new ButtonType("仍要儲存", ButtonData.OK_DONE);
                ButtonType no = new ButtonType("取消", ButtonData.CANCEL_CLOSE);
                Alert a = new Alert(Alert.AlertType.CONFIRMATION,
                        "這個時段與「" + o.getTitle() + "」(" + TimeUtil.clock(o.getStartMin()) + "–"
                        + TimeUtil.endClock(o.getEndMin()) + ")重疊,仍要儲存嗎?", yes, no);
                a.initOwner(owner);
                a.setHeaderText(null);
                Optional<ButtonType> r = a.showAndWait();
                if (!r.isPresent() || r.get() != yes) {
                    ev.consume();
                }
            }
        });

        if (existing != null) {
            Node deleteButton = dlg.getDialogPane().lookupButton(deleteType);
            deleteButton.addEventFilter(ActionEvent.ACTION, ev -> {
                ButtonType yes = new ButtonType("刪除", ButtonData.OK_DONE);
                ButtonType no = new ButtonType("取消", ButtonData.CANCEL_CLOSE);
                Alert a = new Alert(Alert.AlertType.CONFIRMATION,
                        "確定要刪除「" + existing.getTitle() + "」嗎?"
                        + (existing.isWeekly() ? "\n每週重複的行程會整個刪除。" : ""), yes, no);
                a.initOwner(owner);
                a.setHeaderText(null);
                Optional<ButtonType> r = a.showAndWait();
                if (!r.isPresent() || r.get() != yes) {
                    ev.consume();
                }
            });
        }

        Optional<ButtonType> result = dlg.showAndWait();
        if (!result.isPresent()) {
            return;
        }
        if (result.get() == deleteType && existing != null) {
            model.remove(existing);
        } else if (result.get() == saveType) {
            String title = titleField.getText() == null ? "" : titleField.getText().trim();
            if (title.isEmpty()) {
                title = typeBox.getValue().label();
            }
            CalendarEvent created = new CalendarEvent(null, title, typeBox.getValue(), datePicker.getValue(),
                    TimeUtil.parseClock(startBox.getValue()), TimeUtil.parseClock(endBox.getValue()),
                    weeklyBox.isSelected());
            if (existing != null) {
                model.remove(existing);
            }
            model.add(created);
        } else {
            return;
        }
        model.save();
        onChange.run();
    }

    private static void warn(Window owner, String message) {
        Alert a = new Alert(Alert.AlertType.WARNING, message, ButtonType.OK);
        a.initOwner(owner);
        a.setHeaderText(null);
        a.showAndWait();
    }
}
