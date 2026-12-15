package kt37.w14hw;

import java.time.LocalDate;

/** 時間顯示與解析的小工具。時間一律以「當天 0 點起算的分鐘數」表示。 */
public final class TimeUtil {

    private static final String[] DAY_NAMES = {"週一", "週二", "週三", "週四", "週五", "週六", "週日"};

    private TimeUtil() {
    }

    public static String dayName(LocalDate d) {
        return DAY_NAMES[d.getDayOfWeek().getValue() - 1];
    }

    /** 分鐘數轉 "HH:mm";1440 顯示為 "24:00"。 */
    public static String clock(int minutes) {
        if (minutes == 1440) {
            return "24:00";
        }
        int m = Math.floorMod(minutes, 1440);
        return String.format("%02d:%02d", m / 60, m % 60);
    }

    /** 就寢時間可能跨過午夜,超過 1440 的部分標示「次日」。 */
    public static String bedClock(int absMinutes) {
        if (absMinutes >= 1440) {
            return "次日 " + clock(absMinutes - 1440);
        }
        return clock(absMinutes);
    }

    /** 結束時間可能跨到隔天:超過 24:00 的部分顯示為「次日 HH:mm」。 */
    public static String endClock(int minutes) {
        if (minutes > 1440) {
            return "次日 " + clock(minutes - 1440);
        }
        return clock(minutes);
    }

    /** "HH:mm" 轉分鐘數,"24:00" 為 1440,"次日 06:00" 為 1800。 */
    public static int parseClock(String s) {
        String t = s.trim();
        int extra = 0;
        if (t.startsWith("次日")) {
            extra = 1440;
            t = t.substring(2).trim();
        }
        String[] p = t.split(":");
        return extra + Integer.parseInt(p[0]) * 60 + Integer.parseInt(p[1]);
    }

    /** 例如 "7 小時 30 分"、"8 小時"、"45 分"。 */
    public static String duration(int minutes) {
        if (minutes < 0) {
            minutes = 0;
        }
        int h = minutes / 60;
        int m = minutes % 60;
        if (h == 0) {
            return m + " 分";
        }
        if (m == 0) {
            return h + " 小時";
        }
        return h + " 小時 " + m + " 分";
    }
}
