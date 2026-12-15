package kt37.w14hw;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 依行事曆排出每天的睡眠(主睡眠 + 午休),不限定在晚上,夜班也能用。
 *
 * 做法:
 * 1. 每個行程前後都不能睡:行程之後要留「通勤盥洗」時間(預設 90 分鐘),
 *    上班/上課之前要留「通勤與準備」時間。把這些時段合併,剩下的就是可以睡的空檔。
 * 2. 空檔若涵蓋「平常睡眠時段」(平常起床時間往前推目標睡眠時數),就睡在那個時段;
 *    如果行程太晚結束,就從空檔開頭起算,睡滿目標時數(等於晚起補眠)。
 * 3. 夜班之後的白天空檔(沒有涵蓋平常睡眠時段)則從空檔開頭就開始睡。
 * 4. 睡眠仍不足目標時,在當天其他空檔安排午休(20 到 90 分鐘)補足。
 *
 * 時間以「weekStart 當天 0 點起算的分鐘數」表示,可以是負數或超過 1440。
 */
public final class SleepAdvisor {

    /** 行程結束後預留的通勤與盥洗時間預設值(分鐘)。 */
    public static final int DEFAULT_WIND_DOWN_MIN = 90;

    private static final int MIN_MAIN_SLEEP = 180;
    private static final int MIN_NAP = 20;
    private static final int MAX_NAP = 90;
    private static final int NAP_GAP = 180;
    private static final int RECOVERY_SLEEP = 240;
    private static final int FIRST = -3;
    private static final int LAST = 9;

    public enum Level {
        GOOD, WARN, BAD
    }

    /** 一段建議睡眠。 */
    public static final class Block {
        public final int startAbs;
        public final int endAbs;
        public final boolean nap;
        /** 夜班剛結束後的過渡補眠(睡幾小時就好,晚上再照平常時間睡)。 */
        public final boolean recovery;

        Block(int startAbs, int endAbs, boolean nap, boolean recovery) {
            this.startAbs = startAbs;
            this.endAbs = endAbs;
            this.nap = nap;
            this.recovery = recovery;
        }

        public int length() {
            return endAbs - startAbs;
        }
    }

    /** 某一天(以「醒來的那天」計)的睡眠安排。 */
    public static final class DayPlan {
        public final LocalDate date;
        public final int dayIndex;
        public final List<Block> blocks;
        public final int totalMin;
        public final int deficitMin;
        public final Level level;
        public final String note;

        DayPlan(LocalDate date, int dayIndex, List<Block> blocks, int totalMin, int deficitMin,
                Level level, String note) {
            this.date = date;
            this.dayIndex = dayIndex;
            this.blocks = blocks;
            this.totalMin = totalMin;
            this.deficitMin = deficitMin;
            this.level = level;
            this.note = note;
        }
    }

    public static final class Result {
        /** 範圍內所有睡眠(用來在行事曆上畫淡紫色底)。 */
        public final List<Block> blocks;
        /** weekStart 起 7 天的安排。 */
        public final List<DayPlan> days;

        Result(List<Block> blocks, List<DayPlan> days) {
            this.blocks = blocks;
            this.days = days;
        }
    }

    private SleepAdvisor() {
    }

    private static int dayOfEnd(int endAbs) {
        return Math.floorDiv(endAbs - 1, 1440);
    }

    public static Result plan(CalendarModel model, LocalDate weekStart, int targetMin, int prepMin,
            int windDownMin, int normalWakeMin) {
        // 1. 不能睡的時段
        List<int[]> busy = new ArrayList<>();
        for (int k = FIRST; k <= LAST; k++) {
            for (CalendarEvent e : model.eventsOn(weekStart.plusDays(k))) {
                int lead = e.getType().isFixed() ? prepMin : 0;
                busy.add(new int[]{k * 1440 + e.getStartMin() - lead, k * 1440 + e.getEndMin() + windDownMin});
            }
        }
        busy.sort(Comparator.comparingInt((int[] a) -> a[0]));
        List<int[]> merged = new ArrayList<>();
        for (int[] b : busy) {
            if (!merged.isEmpty() && b[0] <= merged.get(merged.size() - 1)[1]) {
                int[] last = merged.get(merged.size() - 1);
                last[1] = Math.max(last[1], b[1]);
            } else {
                merged.add(new int[]{b[0], b[1]});
            }
        }

        // 2. 可以睡的空檔
        int rangeStart = FIRST * 1440;
        int rangeEnd = (LAST + 1) * 1440;
        List<int[]> windows = new ArrayList<>();
        int cursor = rangeStart;
        for (int[] m : merged) {
            if (m[0] > cursor) {
                windows.add(new int[]{cursor, m[0]});
            }
            cursor = Math.max(cursor, m[1]);
        }
        if (rangeEnd > cursor) {
            windows.add(new int[]{cursor, rangeEnd});
        }

        int[] total = new int[LAST - FIRST + 2];
        List<Block> blocks = new ArrayList<>();
        List<int[]> extra = new ArrayList<>();

        // 3. 空檔涵蓋平常睡眠時段 → 睡在那裡
        for (int[] w : windows) {
            List<Block> inWin = new ArrayList<>();
            for (int k = FIRST + 1; k <= LAST; k++) {
                int wake = k * 1440 + normalWakeMin;
                int slotStart = wake - targetMin;
                if (slotStart < w[1] && wake > w[0]) {
                    int start = Math.max(w[0], slotStart);
                    int end = Math.min(w[1], start + targetMin);
                    if (end - start >= MIN_MAIN_SLEEP) {
                        Block b = new Block(start, end, false, false);
                        inWin.add(b);
                        blocks.add(b);
                        total[dayOfEnd(end) - FIRST] += end - start;
                    }
                }
            }
            if (inWin.isEmpty()) {
                if (w[1] - w[0] >= MIN_NAP) {
                    extra.add(new int[]{w[0], w[1], 0});
                }
            } else {
                // 主睡眠以外的清醒時段,留給午休/過渡補眠使用(午休要離就寢時間至少 3 小時)
                int from = w[0];
                for (Block b : inWin) {
                    int to = b.startAbs - NAP_GAP;
                    if (to - from >= MIN_NAP) {
                        extra.add(new int[]{from, to, 1});
                    }
                    from = b.endAbs;
                }
                if (w[1] - from >= MIN_NAP) {
                    extra.add(new int[]{from, w[1], 0});
                }
            }
        }

        // 4. 其他空檔:夜班後的白天睡眠,或睡不夠時的午休
        extra.sort(Comparator.comparingInt((int[] a) -> a[0]));
        for (int[] w : extra) {
            int dStart = Math.floorDiv(w[0], 1440);
            if (dStart - FIRST < 0 || dStart - FIRST >= total.length) {
                continue;
            }
            int have = total[dStart - FIRST];
            int need = targetMin - have;
            if (need < MIN_NAP) {
                continue;
            }
            int len = Math.min(w[1] - w[0], need);
            if (have == 0 && len >= MIN_MAIN_SLEEP) {
                boolean recovery = w[2] == 1;
                if (recovery) {
                    len = Math.min(len, RECOVERY_SLEEP);
                }
                blocks.add(new Block(w[0], w[0] + len, false, recovery));
                total[dayOfEnd(w[0] + len) - FIRST] += len;
            } else {
                len = Math.min(len, MAX_NAP);
                if (len >= MIN_NAP) {
                    blocks.add(new Block(w[0], w[0] + len, true, false));
                    total[dayOfEnd(w[0] + len) - FIRST] += len;
                }
            }
        }
        blocks.sort(Comparator.comparingInt((Block b) -> b.startAbs));

        // 5. 整理成每天
        List<DayPlan> days = new ArrayList<>();
        boolean anyDaySleep = false;
        for (int i = 0; i < 7; i++) {
            List<Block> mine = new ArrayList<>();
            int sum = 0;
            int napSum = 0;
            for (Block b : blocks) {
                if (dayOfEnd(b.endAbs) == i) {
                    mine.add(b);
                    sum += b.length();
                    if (b.nap) {
                        napSum += b.length();
                    }
                }
            }
            boolean recovery = false;
            for (Block b : mine) {
                recovery |= b.recovery;
            }
            int goal = recovery ? Math.min(targetMin, RECOVERY_SLEEP) : targetMin;
            int deficit = Math.max(0, goal - sum);
            Level level = deficit == 0 ? Level.GOOD : deficit <= 90 ? Level.WARN : Level.BAD;
            days.add(new DayPlan(weekStart.plusDays(i), i, mine, sum, deficit, level,
                    note(mine, sum, napSum, deficit, windDownMin, recovery)));
        }
        return new Result(blocks, days);
    }

    private static String note(List<Block> mine, int sum, int napSum, int deficit, int windDownMin,
            boolean recovery) {
        if (mine.isEmpty()) {
            return "這天找不到可以睡的空檔,請把行程縮短或錯開。";
        }
        if (deficit == 0) {
            if (recovery) {
                return "夜班剛結束的過渡日:先補眠幾小時,晚上再照平常時間就寢,把作息慢慢調回白天。";
            }
            if (napSum > 0) {
                return "靠午休補足了睡眠。";
            }
            return "睡眠充足,維持規律作息。";
        }
        StringBuilder sb = new StringBuilder();
        sb.append(String.format("可睡 %s,比目標少 %s。", TimeUtil.duration(sum), TimeUtil.duration(deficit)));
        if (napSum > 0) {
            sb.append(String.format("已排午休 %s。", TimeUtil.duration(napSum)));
        }
        sb.append(String.format("原因是行程結束後要留 %d 分鐘通勤盥洗,或隔天行程太早。建議把行程提早結束或延後開始,合計約 %s。",
                windDownMin, TimeUtil.duration(((deficit + 14) / 15) * 15)));
        return sb.toString();
    }

    /** 例如「前一天 23:30 – 07:30」。dayIndex 為該段睡眠所屬(醒來)那天的編號。 */
    public static String describe(Block b, int dayIndex) {
        int s = b.startAbs - dayIndex * 1440;
        int e = b.endAbs - dayIndex * 1440;
        String start = s < 0 ? "前一天 " + TimeUtil.clock(s + 1440) : TimeUtil.clock(s);
        return start + " – " + TimeUtil.clock(e);
    }

    /** 整週總結文字。 */
    public static String summarize(List<DayPlan> week, int targetMin) {
        if (week.isEmpty()) {
            return "";
        }
        int sum = 0;
        int warn = 0;
        int bad = 0;
        boolean daySleep = false;
        for (DayPlan p : week) {
            sum += p.totalMin;
            if (p.level == Level.WARN) {
                warn++;
            } else if (p.level == Level.BAD) {
                bad++;
            }
            for (Block b : p.blocks) {
                int startClock = Math.floorMod(b.startAbs, 1440);
                if (!b.nap && startClock >= 5 * 60 && startClock < 17 * 60) {
                    daySleep = true;
                }
            }
        }
        StringBuilder sb = new StringBuilder();
        sb.append(String.format("本週平均每天睡 %s(目標 %s)。", TimeUtil.duration(sum / week.size()),
                TimeUtil.duration(targetMin)));
        if (warn + bad == 0) {
            sb.append("\n睡眠安排很理想,請維持規律作息。");
        } else {
            sb.append(String.format("\n有 %d 天睡眠不足", warn + bad));
            if (bad > 0) {
                sb.append(String.format(",其中 %d 天嚴重不足", bad));
            }
            sb.append("。");
        }
        if (daySleep) {
            sb.append("\n\n你有在白天睡覺的日子(例如夜班後):房間盡量遮光、戴耳塞,"
                    + "睡前 4 小時避免咖啡因。");
        }
        sb.append("\n\n小提醒:成人建議每天睡 7 到 9 小時;午休以 20 到 30 分鐘最不容易昏沉,"
                + "超過 90 分鐘容易影響晚上入睡。");
        return sb.toString();
    }
}
