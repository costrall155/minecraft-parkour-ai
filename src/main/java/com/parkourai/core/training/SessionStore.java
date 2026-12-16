package com.parkourai.core.training;

import com.parkourai.core.model.TrainingSession;

public interface SessionStore {
    void saveSession(TrainingSession session);

    TrainingSession loadActiveSession(String worldId);

    void clearActiveSession(String worldId);
}
