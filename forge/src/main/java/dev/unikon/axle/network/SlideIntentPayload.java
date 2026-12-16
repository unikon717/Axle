package dev.unikon.axle.network;

public record SlideIntentPayload(int sequence, int phase, boolean compact, boolean mantleBoost, byte exitPose) {}
