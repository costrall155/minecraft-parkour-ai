package com.parkourai.core.training;

import com.parkourai.core.model.Point3;

public interface CourseResetHandler {
    boolean reset(Point3 startPosition);

    String name();
}
