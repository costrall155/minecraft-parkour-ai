package com.parkourai.core.training;

import com.parkourai.core.model.TrainingSession;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class InMemorySessionStore implements SessionStore {
    private final Map<String, TrainingSession> activeByWorld = new LinkedHashMap<>();
    private final List<TrainingSession> history = new ArrayList<>();

    @Override
    public void saveSession(TrainingSession session) {
        if (session == null) {
            return;
        }
        if (session.active()) {
            activeByWorld.put(session.worldId(), session);
            return;
        }
        activeByWorld.remove(session.worldId());
        history.add(session);
    }

    @Override
    public TrainingSession loadActiveSession(String worldId) {
        return activeByWorld.get(worldId);
    }

    @Override
    public void clearActiveSession(String worldId) {
        activeByWorld.remove(worldId);
    }

    public List<TrainingSession> history() {
        return List.copyOf(history);
    }

    public TrainingSession lastSavedActive(String worldId) {
        return activeByWorld.get(worldId);
    }
}
