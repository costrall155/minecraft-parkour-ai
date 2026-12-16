package com.parkourai.core.learning;

import com.parkourai.core.model.StrategyPlan;
import java.util.HashMap;
import java.util.Map;

public final class StrategyMemory {
    private final Map<String, StrategyPlan> plans = new HashMap<>();
    public StrategyPlan get(String context) { return plans.getOrDefault(context, StrategyPlan.baseline()); }
    public void put(String context, StrategyPlan plan) { plans.put(context, plan); }
    public int size() { return plans.size(); }
}
