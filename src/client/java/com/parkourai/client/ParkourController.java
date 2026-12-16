package com.parkourai.client;

import com.parkourai.core.config.ParkourConfig;
import com.parkourai.core.control.AttemptTracker;
import com.parkourai.core.control.CameraController;
import com.parkourai.core.control.CameraSettings;
import com.parkourai.core.control.ControlOutput;
import com.parkourai.core.control.MovementController;
import com.parkourai.core.control.PlayerState;
import com.parkourai.core.control.TeleportDetector;
import com.parkourai.core.learning.Adjustment;
import com.parkourai.core.learning.LearningEngine;
import com.parkourai.core.learning.StatsAccumulator;
import com.parkourai.core.learning.StrategyMemory;
import com.parkourai.core.model.AttemptMetrics;
import com.parkourai.core.model.AttemptOutcome;
import com.parkourai.core.model.AttemptRecord;
import com.parkourai.core.model.CourseDefinition;
import com.parkourai.core.model.CourseEvent;
import com.parkourai.core.model.FailureReason;
import com.parkourai.core.model.MovementProfile;
import com.parkourai.core.model.ObstacleContext;
import com.parkourai.core.model.PerformanceStats;
import com.parkourai.core.model.Platform;
import com.parkourai.core.model.Point3;
import com.parkourai.core.model.ResetMode;
import com.parkourai.core.model.RoutePlan;
import com.parkourai.core.model.RouteStep;
import com.parkourai.core.model.StrategyPlan;
import com.parkourai.core.model.StrategyRecord;
import com.parkourai.core.model.TargetCandidate;
import com.parkourai.core.model.TrainingSession;
import com.parkourai.core.model.WorldSnapshot;
import com.parkourai.core.sense.RoutePlanner;
import com.parkourai.core.training.CourseTracker;
import com.parkourai.core.training.DelayedBlockWaiter;
import com.parkourai.core.training.TrainingSessionManager;
import com.parkourai.storage.DatabaseService;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

final class ParkourController {
    private final Minecraft mc;
    private final ParkourConfig config;
    private final InputController input;
    private final MinecraftWorldScanner scanner = new MinecraftWorldScanner();
    private final RoutePlanner routePlanner = new RoutePlanner();
    private final LearningEngine learner = new LearningEngine();
    private final StrategyMemory memory = new StrategyMemory();
    private final CameraController camera;
    private final MovementController movement = new MovementController();
    private final TrainingSessionManager training;
    private final TeleportDetector teleport = new TeleportDetector();
    private final DelayedBlockWaiter waiter;
    private final DatabaseService db;

    private StatsAccumulator stats = new StatsAccumulator();
    private long appliedDbVersion = -1L;
    private boolean restoredChecked;
    private MovementProfile profile;
    private CourseTracker courseTracker;

    private boolean running;
    private boolean paused;
    private boolean hudVisible = true;
    private boolean trainingMode;
    private boolean screenWasOpen;
    private boolean jumpIssued;
    private boolean waitingForBlock;
    private boolean resetPending;
    private boolean cameraTurning;
    private boolean sprintActive;
    private int resetDelay;
    private int tickCounter;
    private int ticksSinceLanding = 100;
    private int backtrackCooldown;
    private long lastScanTick = Long.MIN_VALUE;
    private long ignoreTeleportUntilTick;
    private long lastBackupMillis;

    private Object lastLevel;
    private LocalPlayer lastPlayer;
    private WorldSnapshot snapshot;
    private WorldSnapshot previousSnapshot;
    private double lastScanX;
    private double lastScanY;
    private double lastScanZ;
    private Platform currentPlatform;
    private String previousPlatformKey = "";
    private RoutePlan route = RoutePlan.empty();
    private RouteStep currentStep;
    private TargetCandidate target;
    private StrategyPlan plan = StrategyPlan.baseline();
    private AttemptTracker attempt;

    private String lastMessage = "Press K to start";
    private String lastFailure = "None";
    private String nextAdjustment = "None";
    private String targetNote = "None";

    ParkourController(Minecraft mc) {
        this.mc = mc;
        this.config = ParkourConfig.load(ParkourConfig.configFile(mc.gameDirectory.toPath()));
        this.profile = config.profile();
        this.camera = new CameraController(new CameraSettings(
            config.cameraSensitivity(),
            config.maxTurnSpeed(),
            config.cameraAcceleration(),
            config.cameraDeceleration(),
            0.22,
            config.cameraNoise(),
            config.predictiveAim()
        ));
        this.input = new InputController(mc);
        this.db = new DatabaseService(
            ParkourConfig.databaseFile(mc.gameDirectory.toPath()),
            ParkourConfig.backupDirectory(mc.gameDirectory.toPath())
        );
        this.db.setMaxBackups(config.maxBackups());
        this.db.start();
        this.training = new TrainingSessionManager("local", config.course().name(), System::currentTimeMillis, db.sessionStore());
        this.waiter = new DelayedBlockWaiter(Math.max(60, profile.maxWaitTicks()));
        this.courseTracker = new CourseTracker(config.course());
        this.lastBackupMillis = System.currentTimeMillis();
    }

    void tick() {
        tickCounter++;
        applyDatabaseData();
        autoBackupTick();
        handleKeys();

        if (mc.player == null || mc.level == null) {
            if (input.isActive()) {
                input.releaseOwned();
            }
            if (running) {
                stop("World unloaded", false);
            }
            lastLevel = null;
            lastPlayer = null;
            snapshot = null;
            currentPlatform = null;
            return;
        }

        LocalPlayer player = mc.player;
        if (mc.level != lastLevel || player != lastPlayer) {
            if (input.isActive()) {
                input.releaseOwned();
            }
            if (running) {
                if (attempt != null) {
                    completeAttempt(AttemptOutcome.INVALID, FailureReason.WORLD_CHANGED, null);
                }
                stop("World or player changed", false);
            }
            resetAttemptState();
            lastLevel = mc.level;
            lastPlayer = player;
            snapshot = null;
            previousSnapshot = null;
            currentPlatform = null;
            previousPlatformKey = "";
            backtrackCooldown = 0;
            ticksSinceLanding = 100;
            teleport.reset();
            teleport.setLast(positionOf(player));
            lastMessage = "World loaded; press K to start";
            return;
        }

        if (mc.screen != null) {
            if (input.isActive()) {
                input.releaseOwned();
            }
            screenWasOpen = true;
            return;
        }
        screenWasOpen = false;

        if (!running) {
            if (input.isActive()) {
                input.releaseOwned();
            }
            return;
        }
        if (paused) {
            if (input.isActive()) {
                input.releaseOwned();
            }
            return;
        }
        if (!validPlayer(player)) {
            FailureReason stateReason = failureReasonForPlayer(player);
            if (attempt != null) {
                completeAttempt(AttemptOutcome.INVALID, stateReason, null);
            }
            stop(stateReason.explanation(), false);
            return;
        }

        Point3 pos = positionOf(player);
        boolean teleported = teleport.isTeleport(pos);
        if (teleported && tickCounter >= ignoreTeleportUntilTick) {
            if (attempt != null) {
                completeAttempt(AttemptOutcome.INVALID, FailureReason.TELEPORTED, null);
            }
            resetAttemptState();
            input.releaseOwned();
            if (trainingMode) {
                courseTracker.reset();
            }
            lastMessage = "Teleport detected; attempt excluded from learning";
            lastFailure = "teleport detected (excluded)";
            nextAdjustment = "None";
            return;
        }

        if (resetPending) {
            if (input.isActive()) {
                input.releaseOwned();
            }
            resetDelay--;
            if (resetDelay <= 0) {
                resetPending = false;
                requestCourseReset();
            }
            return;
        }

        boolean moved = snapshot == null
            || Math.hypot(player.getX() - lastScanX, player.getZ() - lastScanZ) > 1.25
            || Math.abs(player.getY() - lastScanY) > 1.0;
        if (moved || tickCounter - lastScanTick >= config.scanIntervalTicks()) {
            previousSnapshot = snapshot;
            snapshot = scanner.scan(mc.level, player.blockPosition(), config.scanRadius());
            lastScanTick = tickCounter;
            lastScanX = player.getX();
            lastScanY = player.getY();
            lastScanZ = player.getZ();
        }

        if (trainingMode) {
            CourseEvent event = courseTracker.update(pos);
            if (event == CourseEvent.OUT_OF_BOUNDS) {
                if (attempt != null) {
                    completeAttempt(AttemptOutcome.INVALID, FailureReason.WORLD_CHANGED, null);
                }
                resetAttemptState();
                scheduleCourseReset("Left training boundaries");
                return;
            } else if (event == CourseEvent.CHECKPOINT) {
                training.recordCheckpoint(courseTracker.lastCheckpoint(), System.currentTimeMillis());
                lastMessage = "Checkpoint reached: " + courseTracker.lastCheckpoint();
            } else if (event == CourseEvent.START) {
                lastMessage = "Training start reached";
            } else if (event == CourseEvent.FINISH) {
                handleCourseFinish();
                return;
            }
            training.tick();
        }

        boolean onGround = player.onGround();
        Platform foundPlatform = null;
        if (onGround) {
            foundPlatform = snapshot.platformBelow(player.getX(), player.getY() + 0.15, player.getZ(), 1.1)
                .or(() -> snapshot.platformAt(player.getX(), player.getY(), player.getZ()))
                .orElse(null);
        }

        if (attempt != null && !waitingForBlock) {
            double speed = horizontalSpeed(player);
            attempt.update(pos, onGround, speed, tickCounter);
            if (attempt.isLanded()) {
                completeAttempt(AttemptOutcome.SUCCESS, FailureReason.NONE, null);
                return;
            }
            if (attempt.isFallen()) {
                completeAttempt(AttemptOutcome.FAILURE, attempt.classifyFailure(), null);
                return;
            }
            if (onGround && attempt.hasTakeoff() && foundPlatform != null && target != null
                && !foundPlatform.id().equals(target.platform().id()) && attempt.ticks() > 3) {
                completeAttempt(AttemptOutcome.FAILURE, attempt.classifyFailure(), null);
                return;
            }
            if (attempt.hasTakeoff() && onGround && !attempt.hasLeftStartPlatform()
                && attempt.ticks() > 14 && target != null
                && !target.platform().containsAnywhere(pos.x(), pos.z())) {
                completeAttempt(AttemptOutcome.FAILURE, FailureReason.WRONG_TAKEOFF, null);
                return;
            }
            if (attempt.isTimedOut(180)) {
                completeAttempt(AttemptOutcome.FAILURE, FailureReason.TIMEOUT, null);
                return;
            }
            if (target != null && snapshot.platformById(target.platform().id()).isEmpty() && !onGround) {
                completeAttempt(AttemptOutcome.FAILURE, FailureReason.BLOCK_NOT_READY, null);
                return;
            }
        }

        if (foundPlatform != null) {
            if (currentPlatform != null && !foundPlatform.id().equals(currentPlatform.id())) {
                previousPlatformKey = currentPlatform.id();
                backtrackCooldown = 25;
                ticksSinceLanding = 0;
            }
            currentPlatform = foundPlatform;
        }
        if (backtrackCooldown > 0) {
            backtrackCooldown--;
        }

        if (waitingForBlock) {
            waiter.tick();
            if (waiter.targetPresent(snapshot)) {
                waitingForBlock = false;
                waiter.reset();
                lastMessage = "Delayed block appeared";
            } else if (waiter.timedOut()) {
                waitingForBlock = false;
                waiter.reset();
                attempt = null;
                target = null;
                currentStep = null;
                route = RoutePlan.empty();
                lastFailure = "target block did not appear";
                lastMessage = "Delayed block timed out; choosing another route";
                input.releaseOwned();
                return;
            } else {
                ControlOutput waitingOutput = movement.compute(
                    playerState(player), currentPlatform, target, plan, profile, camera,
                    tickCounter, ticksSinceLanding, jumpIssued, true, target != null, false, null
                );
                applyOutput(player, waitingOutput);
                return;
            }
        }

        boolean needPlan = target == null
            || currentStep == null
            || route.isEmpty()
            || currentPlatform == null
            || snapshot.platformById(target.platform().id()).isEmpty()
            || target.platform().id().equals(currentPlatform.id());
        if (needPlan && !planRoute(player, pos)) {
            return;
        }

        if (target != null && snapshot.platformById(target.platform().id()).isEmpty()) {
            waitingForBlock = true;
            waiter.begin(target.platform().id());
            lastMessage = "Waiting for delayed block";
            ControlOutput waitingOutput = movement.compute(
                playerState(player), currentPlatform, target, plan, profile, camera,
                tickCounter, ticksSinceLanding, jumpIssued, true, true, false, null
            );
            applyOutput(player, waitingOutput);
            return;
        }

        TargetCandidate nextTarget = null;
        boolean prepareNext = false;
        if (!onGround && attempt != null && route.second().isPresent()) {
            TargetCandidate candidateNext = route.second().get().target();
            float nextYaw = MovementController.desiredYaw(
                pos.x(), pos.z(), candidateNext.landingPoint().x(), candidateNext.landingPoint().z()
            );
            float difference = Math.abs(CameraController.wrapDegrees(nextYaw - player.getYRot()));
            if (difference <= 75.0f) {
                prepareNext = true;
                nextTarget = candidateNext;
            }
        }

        ControlOutput output = movement.compute(
            playerState(player), currentPlatform, target, plan, profile, camera,
            tickCounter, ticksSinceLanding, jumpIssued, false, true, prepareNext, nextTarget
        );
        applyOutput(player, output);
        if (output.jump() && !jumpIssued && attempt != null) {
            jumpIssued = true;
            attempt.markTakeoff(pos, horizontalSpeed(player), tickCounter);
            lastMessage = "Jump";
        }
        if (onGround) {
            ticksSinceLanding++;
        }
    }

    private void handleKeys() {
        while (KeyBindings.startStop.consumeClick()) {
            toggleStart();
        }
        while (KeyBindings.pause.consumeClick()) {
            togglePause();
        }
        while (KeyBindings.hud.consumeClick()) {
            hudVisible = !hudVisible;
        }
        while (KeyBindings.stats.consumeClick()) {
            openStats();
        }
        while (KeyBindings.training.consumeClick()) {
            toggleTrainingMode();
        }
    }

    private void toggleStart() {
        if (running) {
            stop("Stopped by user", true);
            return;
        }
        if (mc.player == null || mc.level == null) {
            lastMessage = "No world loaded";
            return;
        }
        if (!validPlayer(mc.player)) {
            lastMessage = "Player state is not safe for a run";
            return;
        }
        running = true;
        paused = false;
        resetAttemptState();
        currentStep = null;
        route = RoutePlan.empty();
        target = null;
        plan = StrategyPlan.baseline();
        camera.reset();
        movement.reset();
        teleport.reset();
        teleport.setLast(positionOf(mc.player));
        ticksSinceLanding = 100;
        lastFailure = "None";
        nextAdjustment = "None";
        if (trainingMode) {
            if (!training.isActive()) {
                training.start();
            } else if (training.isPaused()) {
                training.resume();
            }
            courseTracker = new CourseTracker(config.course());
            lastMessage = "Training session active";
        } else {
            if (training.isActive()) {
                training.pause();
            }
            lastMessage = "Parkour AI started";
        }
    }

    private void togglePause() {
        if (!running) {
            return;
        }
        paused = !paused;
        if (paused) {
            input.releaseOwned();
            if (trainingMode && training.isActive()) {
                training.pause();
            }
            lastMessage = "Paused";
        } else {
            if (trainingMode && training.isActive()) {
                training.resume();
            }
            camera.reset();
            lastMessage = "Resumed";
        }
    }

    private void openStats() {
        if (mc.screen != null) {
            return;
        }
        input.releaseOwned();
        mc.setScreen(new StatsScreen(this));
    }

    void toggleTrainingMode() {
        trainingMode = !trainingMode;
        if (running) {
            stop("Training mode changed; press K to start", true);
        } else if (!trainingMode && training.isActive()) {
            training.pause();
        }
        lastMessage = trainingMode ? "Training mode ON" : "Training mode OFF";
    }

    private void stop(String reason, boolean endTrainingSession) {
        input.releaseOwned();
        running = false;
        paused = false;
        resetPending = false;
        resetAttemptState();
        if (training.isActive()) {
            if (endTrainingSession) {
                training.stop();
            } else {
                training.pause();
            }
        }
        lastMessage = reason;
    }

    private void resetAttemptState() {
        attempt = null;
        target = null;
        currentStep = null;
        route = RoutePlan.empty();
        jumpIssued = false;
        waitingForBlock = false;
        waiter.reset();
        movement.reset();
    }

    private boolean planRoute(LocalPlayer player, Point3 pos) {
        if (snapshot == null || currentPlatform == null) {
            input.releaseOwned();
            target = null;
            currentStep = null;
            route = RoutePlan.empty();
            lastMessage = "Waiting for a ground platform";
            return false;
        }
        Set<String> excluded = new HashSet<>();
        if (backtrackCooldown > 0 && !previousPlatformKey.isBlank()) {
            excluded.add(previousPlatformKey);
        }
        Point3 goal = trainingMode && config.course().hasFinish() ? config.course().finish() : null;
        route = routePlanner.plan(
            snapshot, pos, player.getYRot(), currentPlatform, excluded, memory, profile,
            goal, config.maxRouteSteps()
        );
        if (route.isEmpty()) {
            if (currentStep != null && target != null && snapshot.platformById(target.platform().id()).isEmpty()) {
                waitingForBlock = true;
                waiter.begin(target.platform().id());
                lastMessage = "Waiting for delayed block";
                return true;
            }
            input.releaseOwned();
            target = null;
            currentStep = null;
            waitingForBlock = true;
            waiter.beginForNewPlatform(snapshot);
            lastMessage = "Waiting for delayed platform";
            return true;
        }
        RouteStep step = route.first().orElse(null);
        if (step == null) {
            return false;
        }
        TargetCandidate candidate = step.target();
        target = candidate;
        currentStep = step;
        if (snapshot.platformById(candidate.platform().id()).isEmpty()) {
            waitingForBlock = true;
            waiter.begin(candidate.platform().id());
            lastMessage = "Waiting for delayed block";
            return true;
        }
        ObstacleContext context = ObstacleContext.of(
            candidate.gap(), candidate.heightDelta(), candidate.direction(),
            candidate.platform(), candidate.movementType()
        );
        StrategyPlan selected = memory.planForContext(context);
        if (selected.movementType() != candidate.movementType()) {
            selected = selected.withMovementType(candidate.movementType());
        }
        plan = selected;
        attempt = new AttemptTracker(currentPlatform, target, plan, pos, tickCounter);
        jumpIssued = false;
        waitingForBlock = false;
        waiter.reset();
        nextAdjustment = "None";
        lastMessage = "Target: " + candidate.movementType().label() + " " + candidate.direction().label();
        return true;
    }

    private void applyOutput(LocalPlayer player, ControlOutput output) {
        if (Math.abs(output.yawDelta()) > 0.001f) {
            player.turn(output.yawDelta() / 0.15, 0.0);
        }
        if (Math.abs(output.pitchDelta()) > 0.001f) {
            player.turn(0.0, output.pitchDelta() / 0.15);
        }
        player.setYHeadRot(player.getYRot());
        input.apply(output);
        cameraTurning = Math.abs(output.yawDelta()) > 0.05f || Math.abs(output.pitchDelta()) > 0.05f;
        sprintActive = output.sprint();
        targetNote = output.note();
    }

    private void completeAttempt(AttemptOutcome outcome, FailureReason reason, String overrideExplanation) {
        if (attempt == null || target == null || target.platform() == null) {
            return;
        }
        Platform targetPlatform = target.platform();
        FailureReason safeReason = reason == null ? FailureReason.NONE : reason;
        AttemptMetrics metrics = attempt.metrics(outcome, safeReason);
        if (outcome == AttemptOutcome.FAILURE && metrics.failureReason() == FailureReason.NONE) {
            metrics = metrics.withFailureReason(FailureReason.UNKNOWN);
        }
        ObstacleContext context = ObstacleContext.of(
            metrics.gap(), metrics.heightDelta(), metrics.direction(),
            targetPlatform, plan.movementType()
        );
        String contextKey = context.key();
        long now = System.currentTimeMillis();
        Adjustment adjustment = learner.adjust(plan, metrics, outcome, context, profile);
        String explanation = overrideExplanation == null || overrideExplanation.isBlank()
            ? adjustment.explanation()
            : overrideExplanation;

        if (outcome == AttemptOutcome.SUCCESS) {
            memory.recordSuccess(contextKey, plan, metrics.landingAccuracy(), now);
        } else if (outcome == AttemptOutcome.FAILURE) {
            memory.recordFailure(contextKey, plan, adjustment.nextPlan(), metrics.failureReason(), metrics, now);
        }
        StrategyRecord strategyRecord = memory.get(contextKey);
        AttemptRecord record = new AttemptRecord(
            0L,
            training.isActive() ? training.sessionId() : "",
            contextKey,
            outcome,
            metrics.failureReason(),
            explanation,
            metrics,
            plan,
            plan.version(),
            "local",
            now
        );
        stats.add(record);
        stats.updateStrategies(memory);
        if (db != null) {
            db.submitAttempt(record, strategyRecord, training.current());
        }
        if (training.isActive()) {
            training.recordAttempt(outcome, now);
        }

        if (outcome == AttemptOutcome.SUCCESS) {
            plan = adjustment.nextPlan();
            lastFailure = "None";
            lastMessage = explanation;
            nextAdjustment = adjustment.nextChange();
            previousPlatformKey = currentPlatform == null ? "" : currentPlatform.id();
            currentPlatform = targetPlatform;
            ticksSinceLanding = 0;
            backtrackCooldown = 25;
            attempt = null;
            target = null;
            currentStep = null;
            route = RoutePlan.empty();
            jumpIssued = false;
            waitingForBlock = false;
            waiter.reset();
        } else if (outcome == AttemptOutcome.FAILURE) {
            plan = adjustment.nextPlan();
            lastFailure = metrics.failureReason().label();
            lastMessage = explanation;
            nextAdjustment = adjustment.nextChange();
            attempt = null;
            target = null;
            currentStep = null;
            route = RoutePlan.empty();
            jumpIssued = false;
            waitingForBlock = false;
            waiter.reset();
            input.releaseOwned();
            boolean hasTeleportReset = trainingMode
                && config.course().hasStart()
                && config.course().resetMode() == ResetMode.TELEPORT_TO_START;
            if (hasTeleportReset) {
                resetPending = true;
                resetDelay = 10;
                lastMessage = explanation + " Resetting to start.";
            } else if (mc.player != null && currentPlatform != null
                && mc.player.getY() < currentPlatform.topY() - 2.5) {
                stop("Fell off the course; press K to restart", false);
            }
        } else {
            plan = adjustment.nextPlan();
            lastFailure = "invalid attempt (excluded): " + metrics.failureReason().label();
            lastMessage = explanation;
            nextAdjustment = "None (invalid attempt)";
            attempt = null;
            target = null;
            currentStep = null;
            route = RoutePlan.empty();
            jumpIssued = false;
            waitingForBlock = false;
            waiter.reset();
            input.releaseOwned();
        }
    }

    private void scheduleCourseReset(String reason) {
        if (trainingMode && config.course().hasStart()
            && config.course().resetMode() == ResetMode.TELEPORT_TO_START) {
            resetPending = true;
            resetDelay = 10;
            lastMessage = reason + "; resetting to start";
        } else {
            stop(reason, false);
        }
    }

    private void requestCourseReset() {
        CourseDefinition course = config.course();
        if (!course.hasStart()) {
            stop("No start marker configured", false);
            return;
        }
        if (course.resetMode() == ResetMode.TELEPORT_TO_START) {
            ClientCourseResetHandler handler = new ClientCourseResetHandler(mc, course.resetMode());
            if (handler.reset(course.start())) {
                ignoreTeleportUntilTick = tickCounter + 20;
                courseTracker.reset();
                resetAttemptState();
                ticksSinceLanding = 100;
                lastMessage = "Teleported to course start";
                return;
            }
        }
        stop("Course reset needs a configured reset handler", false);
    }

    private void handleCourseFinish() {
        boolean repeat = config.course().repeat();
        TrainingSession session = training.recordLapFinished(repeat, System.currentTimeMillis());
        lastMessage = "Course finished; laps: " + session.laps();
        lastFailure = "None";
        resetAttemptState();
        if (input.isActive()) {
            input.releaseOwned();
        }
        if (repeat && config.course().resetMode() == ResetMode.TELEPORT_TO_START) {
            resetPending = true;
            resetDelay = 10;
        } else if (repeat) {
            stop("Course finished; press K to train again", false);
        } else {
            stop("Course finished; training session paused", false);
        }
    }

    private void applyDatabaseData() {
        if (db == null || !db.isReady()) {
            return;
        }
        long version = db.loadedVersion();
        if (version == appliedDbVersion) {
            return;
        }
        appliedDbVersion = version;
        DatabaseService.LoadedData data = db.loaded();
        memory.loadFrom(data.strategies());
        stats = StatsAccumulator.from(data.stats());
        stats.updateStrategies(memory);
        if (!restoredChecked) {
            restoredChecked = true;
            TrainingSession saved = data.activeSession();
            if (saved != null && saved.active() && !saved.finished()) {
                training.restore(saved);
                training.pause();
                trainingMode = true;
                courseTracker = new CourseTracker(config.course());
                lastMessage = "Recovered training session; press K to resume";
            }
        }
    }

    private void autoBackupTick() {
        if (db == null || !db.isReady() || !config.autoBackup()) {
            return;
        }
        long now = System.currentTimeMillis();
        long interval = Math.max(1, config.backupIntervalMinutes()) * 60000L;
        if (now - lastBackupMillis >= interval) {
            lastBackupMillis = now;
            db.requestBackup();
        }
    }

    void onDisconnect() {
        input.releaseOwned();
        if (running) {
            stop("Disconnected", false);
        }
        resetAttemptState();
        lastLevel = null;
        lastPlayer = null;
        snapshot = null;
        previousSnapshot = null;
        currentPlatform = null;
    }

    void onClientStopping() {
        input.releaseOwned();
        if (training.isActive()) {
            training.pause();
        }
        if (db != null) {
            db.close();
        }
    }

    void requestBackup() {
        if (db != null) {
            db.requestBackup();
            lastMessage = "Backup requested";
        }
    }

    void requestRestoreLatest() {
        if (db != null) {
            db.requestRestoreLatest();
            lastMessage = "Restore requested";
        }
    }

    void requestCleanup() {
        if (db != null) {
            db.requestCleanupUnverified();
            lastMessage = "Cleanup requested";
        }
    }

    void toggleTrainingModeFromScreen() {
        toggleTrainingMode();
    }

    void cycleProfile() {
        profile = config.cycleProfile();
        config.save(ParkourConfig.configFile(mc.gameDirectory.toPath()));
        lastMessage = "Profile: " + profile.name();
    }

    String profileName() {
        return profile.name();
    }

    boolean isHudVisible() {
        return hudVisible;
    }

    List<String> hudLines() {
        List<String> lines = new ArrayList<>();
        lines.add("Parkour AI [" + stateLabel() + "]  " + profile.name());
        if (target != null && target.platform() != null) {
            lines.add(String.format(
                Locale.ROOT,
                "Target: %s (%d, %.1f, %d) gap %.2f dy %+.2f",
                target.direction().label(),
                (int) Math.floor(target.platform().centerX()),
                target.targetY(),
                (int) Math.floor(target.platform().centerZ()),
                target.gap(),
                target.heightDelta()
            ));
            lines.add("Move: " + target.movementType().label() + " | Strategy: " + plan.describe());
        } else {
            lines.add("Target: none | " + lastMessage);
        }
        String trainingState = trainingMode
            ? (training.isActive() ? (training.isPaused() ? "paused" : "active") : "ready")
            : "off";
        lines.add("Sprint: " + (sprintActive ? "ON" : "OFF")
            + " | Camera: " + (cameraTurning ? "turning" : "settled")
            + " | Training: " + trainingState);
        PerformanceStats current = stats.build(training.current());
        lines.add("Success: " + percent(current.successRate())
            + " (" + current.successes() + "/" + current.totalAttempts() + ")"
            + " | Session: " + String.format(Locale.ROOT, "%.0f s", current.currentSessionSeconds())
            + " | Verified: " + current.verifiedStrategies());
        lines.add("Last failure: " + lastFailure);
        lines.add("Next: " + nextAdjustment);
        if (db != null && !db.isReady()) {
            lines.add(db.failed() ? "DB: unavailable (memory only)" : "DB: starting...");
        }
        return lines;
    }

    List<String> statsLines() {
        List<String> lines = new ArrayList<>();
        PerformanceStats current = stats.build(training.current());
        lines.add("Profile: " + profile.name() + " | Mode: " + (trainingMode ? "training" : "normal")
            + " | State: " + stateLabel());
        lines.add("Training session: " + (training.isActive() ? (training.isPaused() ? "paused" : "active") : "inactive"));
        TrainingSession session = training.current();
        if (session.id() != null && !session.id().isBlank()) {
            lines.add("Session: " + session.id().substring(0, Math.min(8, session.id().length()))
                + " | laps " + session.laps()
                + " | best streak " + session.bestStreak()
                + " | checkpoint " + (session.checkpoint().isBlank() ? "none" : session.checkpoint()));
        }
        lines.add("DB: " + (db == null ? "none" : db.status()));
        lines.add("Last failure: " + lastFailure + " | Next adjustment: " + nextAdjustment);
        lines.addAll(current.lines());
        return lines;
    }

    private String stateLabel() {
        if (!running) {
            return "OFF";
        }
        if (paused) {
            return "PAUSED";
        }
        if (waitingForBlock) {
            return "WAITING BLOCK";
        }
        if (target == null) {
            return "SCANNING";
        }
        if (attempt != null && mc.player != null && !mc.player.onGround()) {
            return "AIRBORNE";
        }
        return "RUNNING";
    }

    private static String percent(double value) {
        return String.format(Locale.ROOT, "%.1f%%", value * 100.0);
    }

    private static boolean validPlayer(LocalPlayer player) {
        return player != null
            && !player.isRemoved()
            && !player.isDeadOrDying()
            && !player.isPassenger()
            && !player.isSpectator()
            && !player.getAbilities().flying
            && !player.isFallFlying()
            && !player.isInWater();
    }

    private static FailureReason failureReasonForPlayer(LocalPlayer player) {
        if (player == null) {
            return FailureReason.PLAYER_LOST_CONTROL;
        }
        if (player.isDeadOrDying()) {
            return FailureReason.PLAYER_DIED;
        }
        return FailureReason.PLAYER_LOST_CONTROL;
    }

    private static Point3 positionOf(LocalPlayer player) {
        return new Point3(player.getX(), player.getY(), player.getZ());
    }

    private static double horizontalSpeed(LocalPlayer player) {
        Vec3 delta = player.getDeltaMovement();
        return Math.hypot(delta.x, delta.z);
    }

    private static PlayerState playerState(LocalPlayer player) {
        Vec3 delta = player.getDeltaMovement();
        return new PlayerState(
            player.getX(),
            player.getY(),
            player.getZ(),
            player.getYRot(),
            player.getXRot(),
            player.onGround(),
            player.isSprinting(),
            delta.y,
            Math.hypot(delta.x, delta.z),
            player.isInWater(),
            player.getAbilities().flying,
            player.isPassenger(),
            player.isDeadOrDying(),
            player.isSpectator()
        );
    }
}
