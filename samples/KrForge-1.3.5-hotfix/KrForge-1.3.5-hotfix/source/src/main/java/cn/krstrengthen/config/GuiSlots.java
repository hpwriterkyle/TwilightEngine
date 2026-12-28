package cn.krstrengthen.config;

public final class GuiSlots {
    private final int equipment;
    private final int stone;
    private final int lucky;
    private final int confirm;

    public GuiSlots(int equipment, int stone, int lucky, int confirm) {
        this.equipment = equipment;
        this.stone = stone;
        this.lucky = lucky;
        this.confirm = confirm;
    }

    public int equipment() {
        return equipment;
    }

    public int stone() {
        return stone;
    }

    public int lucky() {
        return lucky;
    }

    public int confirm() {
        return confirm;
    }

    public boolean isInputSlot(int slot) {
        return slot == equipment || slot == stone || slot == lucky;
    }
}
