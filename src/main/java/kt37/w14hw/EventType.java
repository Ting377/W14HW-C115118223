package kt37.w14hw;

/**
 * 行程類型:上班、上課、娛樂。
 * 上班與上課屬於「固定行程」,會影響睡眠建議中的起床時間。
 */
public enum EventType {
    WORK("上班", "#2563EB", "#DBEAFE", true),
    SCHOOL("上課", "#059669", "#D1FAE5", true),
    LEISURE("娛樂", "#D97706", "#FEF3C7", false);

    private final String label;
    private final String color;
    private final String background;
    private final boolean fixed;

    EventType(String label, String color, String background, boolean fixed) {
        this.label = label;
        this.color = color;
        this.background = background;
        this.fixed = fixed;
    }

    public String label() {
        return label;
    }

    /** 主色(左側色條、圖例)。 */
    public String color() {
        return color;
    }

    /** 淡色背景。 */
    public String background() {
        return background;
    }

    /** 是否為必須準時出席的固定行程。 */
    public boolean isFixed() {
        return fixed;
    }

    @Override
    public String toString() {
        return label;
    }
}
