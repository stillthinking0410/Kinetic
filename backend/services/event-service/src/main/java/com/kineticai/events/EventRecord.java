package com.kinetic.events;

public record EventRecord(long id, String sensorId, double value, String type, String createdAt) {}
