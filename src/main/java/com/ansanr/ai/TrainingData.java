package com.ansanr.ai;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** 训练语料：2000 个意图（MC 知识），分片存放避免单类常量池溢出。 */
public final class TrainingData {

    public record Intent(String id, String[] questions, String answer) {
    }

    public static final Intent[] INTENTS;

    static {
        List<Intent> all = new ArrayList<>(2000);
        all.addAll(Arrays.asList(TrainingDataPart1.intents()));
        all.addAll(Arrays.asList(TrainingDataPart2.intents()));
        all.addAll(Arrays.asList(TrainingDataPart3.intents()));
        all.addAll(Arrays.asList(TrainingDataPart4.intents()));
        all.addAll(Arrays.asList(TrainingDataPart5.intents()));
        all.addAll(Arrays.asList(TrainingDataPart6.intents()));
        all.addAll(Arrays.asList(TrainingDataPart7.intents()));
        all.addAll(Arrays.asList(TrainingDataPart8.intents()));
        all.addAll(Arrays.asList(TrainingDataPart9.intents()));
        all.addAll(Arrays.asList(TrainingDataPart10.intents()));
        all.addAll(Arrays.asList(TrainingDataPart11.intents()));
        all.addAll(Arrays.asList(TrainingDataPart12.intents()));
        all.addAll(Arrays.asList(TrainingDataPart13.intents()));
        all.addAll(Arrays.asList(TrainingDataPart14.intents()));
        all.addAll(Arrays.asList(TrainingDataPart15.intents()));
        all.addAll(Arrays.asList(TrainingDataPart16.intents()));
        all.addAll(Arrays.asList(TrainingDataPart17.intents()));
        all.addAll(Arrays.asList(TrainingDataPart18.intents()));
        all.addAll(Arrays.asList(TrainingDataPart19.intents()));
        all.addAll(Arrays.asList(TrainingDataPart20.intents()));
        all.addAll(Arrays.asList(TrainingDataPart21.intents()));
        all.addAll(Arrays.asList(TrainingDataPart22.intents()));
        all.addAll(Arrays.asList(TrainingDataPart23.intents()));
        all.addAll(Arrays.asList(TrainingDataPart24.intents()));
        all.addAll(Arrays.asList(TrainingDataPart25.intents()));
        all.addAll(Arrays.asList(TrainingDataPart26.intents()));
        all.addAll(Arrays.asList(TrainingDataPart27.intents()));
        all.addAll(Arrays.asList(TrainingDataPart28.intents()));
        all.addAll(Arrays.asList(TrainingDataPart29.intents()));
        all.addAll(Arrays.asList(TrainingDataPart30.intents()));
        INTENTS = all.toArray(new Intent[0]);
    }

    private TrainingData() {
    }
}
