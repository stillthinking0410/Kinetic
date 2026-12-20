package com.kineticai.events;

public record EventRecord(long id, String sensorId, double value, String type, String createdAt) {}
