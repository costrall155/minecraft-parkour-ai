package com.parkourai.core.training;

import com.parkourai.core.model.CourseDefinition;
import com.parkourai.core.model.CourseEvent;
import com.parkourai.core.model.Point3;

public final class CourseTracker {
    private final CourseDefinition course;
    private boolean started;
    private boolean finished;
    private int nextCheckpoint;
    private String lastCheckpoint = "";
    private boolean outOfBounds;

    public CourseTracker(CourseDefinition course) {
        this.course = course == null ? CourseDefinition.empty() : course;
        this.started = !this.course.hasStart();
    }

    public CourseEvent update(Point3 position) {
        outOfBounds = false;
        if (course == null || !course.isConfigured() || position == null) {
            return CourseEvent.NONE;
        }
        if (course.useBoundaries() && course.bounds().isValid() && !course.bounds().contains(position)) {
            outOfBounds = true;
            return CourseEvent.OUT_OF_BOUNDS;
        }
        double radius = course.markerRadius();
        if (!started && course.hasStart() && near(position, course.start(), radius)) {
            started = true;
            finished = false;
            nextCheckpoint = 0;
            lastCheckpoint = "";
            return CourseEvent.START;
        }
        if (nextCheckpoint < course.checkpoints().size()
            && near(position, course.checkpoints().get(nextCheckpoint), radius)) {
            nextCheckpoint++;
            lastCheckpoint = "checkpoint-" + nextCheckpoint;
            return CourseEvent.CHECKPOINT;
        }
        if (course.hasFinish() && near(position, course.finish(), radius)) {
            if (!finished) {
                finished = true;
                return CourseEvent.FINISH;
            }
        }
        return CourseEvent.NONE;
    }

    public void reset() {
        started = !course.hasStart();
        finished = false;
        nextCheckpoint = 0;
        lastCheckpoint = "";
        outOfBounds = false;
    }

    public boolean started() {
        return started;
    }

    public boolean finished() {
        return finished;
    }

    public boolean outOfBounds() {
        return outOfBounds;
    }

    public int nextCheckpoint() {
        return nextCheckpoint;
    }

    public String lastCheckpoint() {
        return lastCheckpoint;
    }

    public CourseDefinition course() {
        return course;
    }

    public static boolean near(Point3 a, Point3 b, double radius) {
        return a != null && b != null && a.distanceTo(b) <= radius;
    }
}
