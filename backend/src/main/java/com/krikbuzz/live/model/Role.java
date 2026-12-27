package com.krikbuzz.live.model;

public enum Role {
    FAN,
    ADMIN;

    public String lowerName() {
        return name().toLowerCase();
    }
}
