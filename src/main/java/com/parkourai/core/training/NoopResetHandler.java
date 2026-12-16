package com.parkourai.core.training;

import com.parkourai.core.model.Point3;

public final class NoopResetHandler implements CourseResetHandler {
    @Override
    public boolean reset(Point3 startPosition) {
        return false;
    }

    @Override
    public String name() {
        return "none";
    }
}
