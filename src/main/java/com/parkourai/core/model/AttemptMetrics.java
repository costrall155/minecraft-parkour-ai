package com.parkourai.core.model;

public record AttemptMetrics(double gap, double heightDelta, double landingDistance,
                              double takeoffSpeed, int ticks, boolean clean) { }
