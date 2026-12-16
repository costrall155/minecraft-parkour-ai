package com.parkourai;

import com.parkourai.core.learning.StrategyMemory;
import com.parkourai.core.model.BlockKind;
import com.parkourai.core.model.Direction8;
import com.parkourai.core.model.MovementProfile;
import com.parkourai.core.model.MovementType;
import com.parkourai.core.model.ObstacleContext;
import com.parkourai.core.model.Platform;
import com.parkourai.core.model.Point3;
import com.parkourai.core.model.RoutePlan;
import com.parkourai.core.model.StrategyPlan;
import com.parkourai.core.model.SurfaceCell;
import com.parkourai.core.model.TargetCandidate;
import com.parkourai.core.model.WorldSnapshot;
import com.parkourai.core.sense.MovementPlanner;
import com.parkourai.core.sense.PlatformGrouper;
import com.parkourai.core.sense.Reachability;
import com.parkourai.core.sense.RoutePlanner;
import com.parkourai.core.sense.TargetSelector;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class WorldModelTest {
    private final TargetSelector selector = new TargetSelector();
    private final MovementPlanner planner = new MovementPlanner();
    private final RoutePlanner routePlanner = new RoutePlanner();

    @Test
    void groupsConnectedCellsIntoPlatformsAndFindsNarrowOnes() {
        PlatformGrouper grouper = new PlatformGrouper();
        List<Platform> platforms = grouper.group(List.of(
            TestFixtures.cell(0, 0, 0),
            TestFixtures.cell(1, 0, 0),
            TestFixtures.cell(0, 0, 1),
            TestFixtures.cell(1, 0, 1),
            TestFixtures.cell(5, 0, 5),
            TestFixtures.cell(6, 0, 5),
            TestFixtures.cell(7, 0, 5)
        ));
        assertThat(platforms).hasSize(2);
        Platform wide = platforms.stream().filter(p -> p.cellCount() == 4).findFirst().orElseThrow();
        Platform narrow = platforms.stream().filter(p -> p.cellCount() == 3).findFirst().orElseThrow();
        assertThat(wide.narrow()).isFalse();
        assertThat(wide.area()).isEqualTo(4.0);
        assertThat(narrow.narrow()).isTrue();
    }

    @Test
    void excludesPlatformsWithoutHeadroom() {
        Platform blocked = new Platform(List.of(TestFixtures.blockedCell(1, 0, 4)));
        assertThat(blocked.hasHeadroom()).isFalse();
        WorldSnapshot world = TestFixtures.world(TestFixtures.block(0, 0, 2, 2), blocked);
        List<TargetCandidate> candidates = selector.evaluate(
            world, 1.0, 1.0, 1.0, 0.0f, world.platforms().get(0),
            Set.of(), new StrategyMemory(), MovementProfile.BALANCED, true, false, false
        );
        assertThat(candidates).isEmpty();
    }

    @Test
    void selectsAllEightDirectionsIncludingBehind() {
        Platform current = TestFixtures.block(0, 0, 2, 2);
        WorldSnapshot world = TestFixtures.world(
            current,
            TestFixtures.block(1, 5, 2, 2),    // ahead
            TestFixtures.block(4, 1, 2, 2),    // left
            TestFixtures.block(-3, 1, 2, 2),   // right
            TestFixtures.block(4, 4, 2, 2),    // ahead-left
            TestFixtures.block(-4, 4, 2, 2),   // ahead-right
            TestFixtures.block(1, -3, 2, 2),   // behind
            TestFixtures.block(4, -3, 2, 2),   // behind-left
            TestFixtures.block(-4, -3, 2, 2)   // behind-right
        );
        List<TargetCandidate> candidates = selector.evaluate(
            world, 1.0, 1.0, 1.0, 0.0f, current,
            Set.of(), new StrategyMemory(), MovementProfile.BALANCED, true, false, false
        );
        for (Direction8 direction : Direction8.values()) {
            assertThat(candidates)
                .as("direction %s", direction)
                .anyMatch(candidate -> candidate.direction() == direction);
        }
        assertThat(candidates).allMatch(TargetCandidate::reachable);
    }

    @Test
    void behindIsExcludedUnlessNecessary() {
        Platform current = TestFixtures.block(0, 0, 2, 2);
        WorldSnapshot world = TestFixtures.world(current, TestFixtures.block(1, -3, 2, 2));
        List<TargetCandidate> forwardOnly = selector.evaluate(
            world, 1.0, 1.0, 1.0, 0.0f, current,
            Set.of(), new StrategyMemory(), MovementProfile.BALANCED, false, false, false
        );
        assertThat(forwardOnly).isEmpty();
        assertThat(selector.select(
            world, 1.0, 1.0, 1.0, 0.0f, current, "", new StrategyMemory(),
            MovementProfile.BALANCED, false, false
        )).isEmpty();

        List<TargetCandidate> withBehind = selector.evaluate(
            world, 1.0, 1.0, 1.0, 0.0f, current,
            Set.of(), new StrategyMemory(), MovementProfile.BALANCED, true, true, false
        );
        assertThat(withBehind).hasSize(1);
        assertThat(withBehind.get(0).direction()).isEqualTo(Direction8.BEHIND);
        assertThat(withBehind.get(0).behind()).isTrue();
    }

    @Test
    void doesNotSelectClosestPlatformWhenItIsWorse() {
        Platform current = TestFixtures.block(0, 0, 2, 2);
        Platform closerNarrowSide = TestFixtures.block(-2, 1, 1, 2);
        Platform fartherWideAhead = TestFixtures.block(0, 4, 2, 2);
        WorldSnapshot world = TestFixtures.world(current, closerNarrowSide, fartherWideAhead);
        TargetCandidate selected = selector.select(
            world, 1.0, 1.0, 1.0, 0.0f, current, "", new StrategyMemory(),
            MovementProfile.BALANCED, false, false
        ).orElseThrow();
        assertThat(selected.platform().id()).isEqualTo(fartherWideAhead.id());
        assertThat(selected.direction()).isEqualTo(Direction8.AHEAD);
    }

    @Test
    void verifiedMemoryMakesThePlannerPreferAKnownRoute() {
        Platform current = TestFixtures.block(0, 0, 2, 2);
        Platform near = TestFixtures.block(0, 3, 2, 2);
        Platform far = TestFixtures.block(0, 4, 2, 2);
        WorldSnapshot world = TestFixtures.world(current, near, far);
        StrategyMemory memory = new StrategyMemory();
        ObstacleContext farContext = ObstacleContext.of(
            2.0, 0.0, Direction8.AHEAD, far, MovementType.SPRINT_JUMP
        );
        StrategyPlan plan = StrategyPlan.baseline(MovementType.SPRINT_JUMP).withSprint(true);
        for (int i = 0; i < 3; i++) {
            memory.recordSuccess(farContext.key(), plan, 0.95, 1000L + i);
        }
        assertThat(memory.get(farContext.key()).verified()).isTrue();
        TargetCandidate selected = selector.select(
            world, 1.0, 1.0, 1.0, 0.0f, current, "", memory,
            MovementProfile.BALANCED, false, false
        ).orElseThrow();
        assertThat(selected.platform().id()).isEqualTo(far.id());
    }

    @Test
    void stairsSlabsAndNarrowPlatformsGetTheirOwnMovementTypes() {
        Platform current = TestFixtures.block(0, 0, 2, 2);
        Platform stair = TestFixtures.block(0, 0, 2, 2, 2, BlockKind.STAIR);
        Platform slab = TestFixtures.block(2, 0, 0, 2, 2, BlockKind.SLAB);
        Platform narrow = TestFixtures.narrow(1, 0, 4);
        Platform wide = TestFixtures.block(0, 4, 2, 2);

        assertThat(planner.choose(current, stair, 0.0, 0.0, Direction8.AHEAD, MovementProfile.BALANCED, false, false))
            .isEqualTo(MovementType.STAIR_CLIMB);
        assertThat(planner.choose(current, slab, 0.0, -0.5, Direction8.AHEAD, MovementProfile.BALANCED, false, false))
            .isEqualTo(MovementType.SLAB_NAV);
        assertThat(planner.choose(current, narrow, 2.0, 0.0, Direction8.AHEAD, MovementProfile.BALANCED, false, false))
            .isEqualTo(MovementType.NARROW_LANDING);
        assertThat(planner.choose(current, wide, 1.5, 0.0, Direction8.AHEAD_RIGHT, MovementProfile.BALANCED, false, false))
            .isEqualTo(MovementType.DIAGONAL_JUMP);
        assertThat(planner.choose(current, wide, 1.5, 0.0, Direction8.RIGHT, MovementProfile.BALANCED, false, false))
            .isEqualTo(MovementType.SIDEWAYS_JUMP);
        assertThat(planner.choose(current, wide, 1.0, 0.0, Direction8.AHEAD, MovementProfile.BALANCED, false, false))
            .isEqualTo(MovementType.SHORT_JUMP);
        assertThat(planner.choose(current, wide, 1.4, 0.0, Direction8.AHEAD, MovementProfile.BALANCED, false, false))
            .isEqualTo(MovementType.NORMAL_JUMP);
        assertThat(planner.choose(current, wide, 2.0, 0.0, Direction8.AHEAD, MovementProfile.BALANCED, false, false))
            .isEqualTo(MovementType.SPRINT_JUMP);
        assertThat(planner.choose(current, wide, 3.2, 0.0, Direction8.AHEAD, MovementProfile.BALANCED, false, false))
            .isEqualTo(MovementType.LONG_JUMP);
        assertThat(planner.choose(current, wide, 1.5, 0.0, Direction8.AHEAD, MovementProfile.BALANCED, true, false))
            .isEqualTo(MovementType.CONSECUTIVE_JUMP);
        assertThat(planner.choose(current, wide, 1.0, 1.0, Direction8.AHEAD, MovementProfile.BALANCED, false, false))
            .isEqualTo(MovementType.ASCEND);
        assertThat(planner.choose(current, wide, 1.0, -1.0, Direction8.AHEAD, MovementProfile.BALANCED, false, false))
            .isEqualTo(MovementType.DESCEND);
        assertThat(planner.choose(current, wide, 1.0, 0.0, Direction8.AHEAD, MovementProfile.BALANCED, false, true))
            .isEqualTo(MovementType.WAIT_FOR_BLOCK);
    }

    @Test
    void reachabilityUsesGapHeightAndSprint() {
        Platform current = TestFixtures.block(0, 0, 2, 2);
        Platform target = TestFixtures.block(0, 4, 2, 2);
        assertThat(Reachability.edgeGap(current, target)).isEqualTo(2.0);
        assertThat(Reachability.canReach(current, target, 2.0, 0.0, false, MovementProfile.BALANCED)).isTrue();
        assertThat(Reachability.canReach(current, target, 2.6, 0.0, false, MovementProfile.BALANCED)).isFalse();
        assertThat(Reachability.canReach(current, target, 2.6, 0.0, true, MovementProfile.BALANCED)).isTrue();
        assertThat(Reachability.canReach(current, target, 1.0, 1.0, true, MovementProfile.BALANCED)).isTrue();
        assertThat(Reachability.canReach(current, target, 1.0, 1.3, true, MovementProfile.BALANCED)).isFalse();
        assertThat(Reachability.canReach(current, target, 0.0, 1.0, false, MovementProfile.BALANCED)).isTrue();
        assertThat(Reachability.canReach(current, target, 0.0, 1.2, false, MovementProfile.BALANCED)).isFalse();
    }

    @Test
    void landingSafetyFavoursWidePlatformsWithHeadroom() {
        Platform current = TestFixtures.block(0, 0, 2, 2);
        Platform wide = TestFixtures.block(0, 4, 2, 2);
        Platform narrow = TestFixtures.narrow(1, 0, 4);
        WorldSnapshot world = TestFixtures.world(current, wide, narrow);
        List<TargetCandidate> candidates = selector.evaluate(
            world, 1.0, 1.0, 1.0, 0.0f, current,
            Set.of(), new StrategyMemory(), MovementProfile.BALANCED, false, false, false
        );
        TargetCandidate wideCandidate = candidates.stream()
            .filter(c -> c.platform().id().equals(wide.id())).findFirst().orElseThrow();
        TargetCandidate narrowCandidate = candidates.stream()
            .filter(c -> c.platform().id().equals(narrow.id())).findFirst().orElseThrow();
        assertThat(wideCandidate.landingSafety()).isGreaterThan(narrowCandidate.landingSafety());
        assertThat(wideCandidate.score()).isLessThan(narrowCandidate.score());
    }

    @Test
    void routePlannerBuildsMultiStepRouteToGoal() {
        Platform start = TestFixtures.block(0, 0, 2, 2);
        Platform step1 = TestFixtures.block(0, 3, 2, 2);
        Platform step2 = TestFixtures.block(0, 6, 2, 2);
        Platform step3 = TestFixtures.block(0, 9, 2, 2);
        WorldSnapshot world = TestFixtures.world(start, step1, step2, step3);
        Point3 goal = new Point3(1.0, 1.0, 10.0);
        RoutePlan route = routePlanner.plan(
            world, new Point3(1.0, 1.0, 1.0), 0.0f, start, Set.of(),
            new StrategyMemory(), MovementProfile.BALANCED, goal, 4
        );
        assertThat(route.size()).isEqualTo(3);
        assertThat(route.steps().get(0).target().platform().id()).isEqualTo(step1.id());
        assertThat(route.steps().get(1).target().platform().id()).isEqualTo(step2.id());
        assertThat(route.steps().get(2).target().platform().id()).isEqualTo(step3.id());
    }

    @Test
    void routePlannerTurnsAroundOnlyWhenNoForwardRouteExists() {
        Platform start = TestFixtures.block(0, 0, 2, 2);
        Platform behind = TestFixtures.block(0, -3, 2, 2);
        WorldSnapshot world = TestFixtures.world(start, behind);
        RoutePlan route = routePlanner.plan(
            world, new Point3(1.0, 1.0, 1.0), 0.0f, start, Set.of(),
            new StrategyMemory(), MovementProfile.BALANCED, new Point3(1.0, 1.0, -2.0), 3
        );
        assertThat(route.isEmpty()).isFalse();
        assertThat(route.first().orElseThrow().target().direction()).isEqualTo(Direction8.BEHIND);
    }
}
