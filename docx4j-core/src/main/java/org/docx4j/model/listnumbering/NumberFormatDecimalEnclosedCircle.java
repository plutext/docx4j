package org.docx4j.model.listnumbering;

public class NumberFormatDecimalEnclosedCircle extends LabelFormatter {
    String[] DECIMAL_ENCLOSED_CIRCLE_CHARACTERS = {"①", "②", "③", "④", "⑤", "⑥", "⑦", "⑧", "⑨", "⑩",
            "⑪", "⑫", "⑬", "⑭", "⑮", "⑯", "⑰", "⑱", "⑲", "⑳"};

    private final int last;

    public NumberFormatDecimalEnclosedCircle() {
        this(20);
    }

    /** @param last the last number with a circle; Word has 10 in decimalEnclosedCircleChinese */
    NumberFormatDecimalEnclosedCircle(int last) {
        this.last = last;
    }

    @Override
    public String format(int in) {
        if (in <= 0 || in > last) {
            throw new NumberFormatException("Numbers must be in range 1-" + last);
        }
        return DECIMAL_ENCLOSED_CIRCLE_CHARACTERS[in - 1];
    }
}
