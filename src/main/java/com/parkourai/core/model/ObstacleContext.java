package com.parkourai.core.model;

public record ObstacleContext(
    int gapBucket,
    int heightBucket,
    Direction8 direction,
    int landingSizeBucket,
    MovementType movementType,
    boolean slab,
    boolean stair,
    int headroomBucket
) {
    public ObstacleContext {
        if (direction == null) {
            direction = Direction8.AHEAD;
        }
        if (movementType == null) {
            movementType = MovementType.NORMAL_JUMP;
        }
    }

    public static ObstacleContext of(
        double gap,
        double heightDelta,
        Direction8 direction,
        Platform target,
        MovementType movementType
    ) {
        int gapBucket = (int) Math.round(Math.max(0.0, gap) * 2.0);
        int heightBucket = (int) Math.round(heightDelta * 2.0);
        int sizeBucket;
        if (target == null || target.narrow()) {
            sizeBucket = 0;
        } else if (target.area() <= 2.0) {
            sizeBucket = 1;
        } else if (target.area() <= 6.0) {
            sizeBucket = 2;
        } else {
            sizeBucket = 3;
        }
        int headroomBucket = target != null && target.hasHeadroom() ? 2 : 0;
        boolean slab = target != null && target.kind() == BlockKind.SLAB;
        boolean stair = target != null && target.kind() == BlockKind.STAIR;
        return new ObstacleContext(
            gapBucket,
            heightBucket,
            direction,
            sizeBucket,
            movementType,
            slab,
            stair,
            headroomBucket
        );
    }

    public String key() {
        return "g" + gapBucket
            + ":h" + heightBucket
            + ":d" + direction.name()
            + ":l" + landingSizeBucket
            + ":m" + movementType.name()
            + ":s" + (slab ? 1 : 0)
            + ":t" + (stair ? 1 : 0)
            + ":r" + headroomBucket;
    }

    public String obstacleType() {
        return movementType.name() + ":" + direction.name();
    }
}
