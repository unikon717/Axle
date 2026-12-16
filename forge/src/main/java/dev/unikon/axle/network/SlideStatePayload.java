package dev.unikon.axle.network;

public record SlideStatePayload(int entityId, int revision, int acknowledgedInput, int phase, boolean compact, byte exitPose) {}
