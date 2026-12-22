package be.rubikub.expenseline.extraction;

import be.rubikub.expenseline.costumEvents.TextIntakeEvent;

public class ModelStrategy {

    private final TextIntakeEvent textIntakeEvent;
    private ModelPicker strategy = ModelPicker.SMALL;

    public ModelPicker getStrategy() {
        return this.strategy;
    }

    public ModelStrategy(TextIntakeEvent textIntakeEvent) {
        this.textIntakeEvent = textIntakeEvent;
        this.determineStrategy();
    }
    private void determineStrategy() {
        if (textIntakeEvent != null && textIntakeEvent.getCharCount() > 2500) {
            this.strategy = ModelPicker.BIG;
        } else {
            this.strategy = ModelPicker.SMALL;
        }
    }
}
