package com.example.dodgeroll;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

final class Entities {
    /**
     * A copy of the level's entities. Looping over the live list while adding or removing
     * entities leaves holes in it (a null entity), which crashes the game.
     */
    static List<Entity> all(ServerLevel level) {
        List<Entity> copy = new ArrayList<>();
        for (Entity entity : level.getAllEntities()) {
            if (entity != null) copy.add(entity);
        }
        return copy;
    }
}
