package com.codingame.game.map;

/** Kind of map. The display name is shown in the viewer and the game summary. */
public enum MapStyle {
    ARENA("Arena"),
    MAZE("Maze"),
    CAVES("Caves"),
    ROOMS("Rooms"),
    LANES("Lanes"),
    ISLANDS("Islands");

    private final String displayName;

    MapStyle(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
