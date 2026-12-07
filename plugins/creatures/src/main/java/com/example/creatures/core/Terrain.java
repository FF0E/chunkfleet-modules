package com.example.creatures.core;

/** The world as the legs see it. The Paper layer answers with block ray casts. */
@FunctionalInterface
public interface Terrain {

    /** Y of the first solid surface found going down from (x, fromY, z) within maxDepth blocks, or NaN if there is none. */
    double groundBelow(double x, double fromY, double z, double maxDepth);
}
