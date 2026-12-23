package dev.oculifelis.hyphae;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.EnumMap;
import java.util.Map;

/** Outline boxes of each fruiting body shape on each face, written by tools/fungus_art.py with the models. */
final class FruitShapes {
    private static final Map<Fungus.Shape, Map<Direction, VoxelShape>> BOXES = new EnumMap<>(Fungus.Shape.class);

    private FruitShapes() {}

    private static void put(Fungus.Shape s, Direction d, double x0, double y0, double z0, double x1, double y1, double z1) {
        BOXES.computeIfAbsent(s, k -> new EnumMap<>(Direction.class)).put(d, Block.box(x0, y0, z0, x1, y1, z1));
    }

    static {
        put(Fungus.Shape.SMOOTH_CRUST, Direction.UP, 1, 0, 1, 15, 1, 15);
        put(Fungus.Shape.SMOOTH_CRUST, Direction.DOWN, 1, -13, 1, 15, -12, 15);
        put(Fungus.Shape.SMOOTH_CRUST, Direction.NORTH, 1, 1, 15, 15, 15, 16);
        put(Fungus.Shape.SMOOTH_CRUST, Direction.EAST, 0, 1, 1, 1, 15, 15);
        put(Fungus.Shape.SMOOTH_CRUST, Direction.SOUTH, 1, 1, 0, 15, 15, 1);
        put(Fungus.Shape.SMOOTH_CRUST, Direction.WEST, 15, 1, 1, 16, 15, 15);
        put(Fungus.Shape.BEADED_CRUST, Direction.UP, 2, 0, 2, 14, 2, 14);
        put(Fungus.Shape.BEADED_CRUST, Direction.DOWN, 2, -13, 2, 14, -11, 14);
        put(Fungus.Shape.BEADED_CRUST, Direction.NORTH, 2, 2, 14, 14, 14, 16);
        put(Fungus.Shape.BEADED_CRUST, Direction.EAST, 0, 2, 2, 2, 14, 14);
        put(Fungus.Shape.BEADED_CRUST, Direction.SOUTH, 2, 2, 0, 14, 14, 2);
        put(Fungus.Shape.BEADED_CRUST, Direction.WEST, 14, 2, 2, 16, 14, 14);
        put(Fungus.Shape.CUP, Direction.UP, 3, 0, 4, 14, 4, 13);
        put(Fungus.Shape.CUP, Direction.DOWN, 3, -13, 4, 14, -9, 13);
        put(Fungus.Shape.CUP, Direction.NORTH, 3, 3, 7, 14, 7, 16);
        put(Fungus.Shape.CUP, Direction.EAST, 0, 3, 3, 9, 7, 14);
        put(Fungus.Shape.CUP, Direction.SOUTH, 2, 3, 0, 13, 7, 9);
        put(Fungus.Shape.CUP, Direction.WEST, 7, 3, 2, 16, 7, 13);
        put(Fungus.Shape.RINGED_SHELF, Direction.UP, 1, 0, 4, 15, 7, 12);
        put(Fungus.Shape.RINGED_SHELF, Direction.DOWN, 1, -13, 4, 15, -6, 12);
        put(Fungus.Shape.RINGED_SHELF, Direction.NORTH, 1, 4, 9, 15, 12, 16);
        put(Fungus.Shape.RINGED_SHELF, Direction.EAST, 0, 4, 1, 7, 12, 15);
        put(Fungus.Shape.RINGED_SHELF, Direction.SOUTH, 1, 4, 0, 15, 12, 7);
        put(Fungus.Shape.RINGED_SHELF, Direction.WEST, 9, 4, 1, 16, 12, 15);
        put(Fungus.Shape.HOOF_CONK, Direction.UP, 2, 0, 4, 14, 7, 13);
        put(Fungus.Shape.HOOF_CONK, Direction.DOWN, 2, -13, 4, 14, -6, 13);
        put(Fungus.Shape.HOOF_CONK, Direction.NORTH, 2, 4, 9, 14, 13, 16);
        put(Fungus.Shape.HOOF_CONK, Direction.EAST, 0, 4, 2, 7, 13, 14);
        put(Fungus.Shape.HOOF_CONK, Direction.SOUTH, 2, 4, 0, 14, 13, 7);
        put(Fungus.Shape.HOOF_CONK, Direction.WEST, 9, 4, 2, 16, 13, 14);
        put(Fungus.Shape.ROSETTE, Direction.UP, 1, 0, 3, 15, 8, 11);
        put(Fungus.Shape.ROSETTE, Direction.DOWN, 1, -13, 3, 15, -5, 11);
        put(Fungus.Shape.ROSETTE, Direction.NORTH, 1, 3, 8, 15, 11, 16);
        put(Fungus.Shape.ROSETTE, Direction.EAST, 0, 3, 1, 8, 11, 15);
        put(Fungus.Shape.ROSETTE, Direction.SOUTH, 1, 3, 0, 15, 11, 8);
        put(Fungus.Shape.ROSETTE, Direction.WEST, 8, 3, 1, 16, 11, 15);
        put(Fungus.Shape.LACQUER_FAN, Direction.UP, 2, 0, 6, 14, 14, 9);
        put(Fungus.Shape.LACQUER_FAN, Direction.DOWN, 2, -13, 6, 14, 1, 9);
        put(Fungus.Shape.LACQUER_FAN, Direction.NORTH, 2, 6, 2, 14, 9, 16);
        put(Fungus.Shape.LACQUER_FAN, Direction.EAST, 0, 6, 2, 14, 9, 14);
        put(Fungus.Shape.LACQUER_FAN, Direction.SOUTH, 2, 6, 0, 14, 9, 14);
        put(Fungus.Shape.LACQUER_FAN, Direction.WEST, 2, 6, 2, 16, 9, 14);
        put(Fungus.Shape.OYSTER_FAN, Direction.UP, 2, 0, 4, 14, 7, 12);
        put(Fungus.Shape.OYSTER_FAN, Direction.DOWN, 2, -13, 4, 14, -6, 12);
        put(Fungus.Shape.OYSTER_FAN, Direction.NORTH, 2, 4, 9, 14, 12, 16);
        put(Fungus.Shape.OYSTER_FAN, Direction.EAST, 0, 4, 2, 7, 12, 14);
        put(Fungus.Shape.OYSTER_FAN, Direction.SOUTH, 2, 4, 0, 14, 12, 7);
        put(Fungus.Shape.OYSTER_FAN, Direction.WEST, 9, 4, 2, 16, 12, 14);
        put(Fungus.Shape.TOOTH, Direction.UP, 4, 0, 2, 12, 7, 14);
        put(Fungus.Shape.TOOTH, Direction.DOWN, 4, -13, 2, 12, -6, 14);
        put(Fungus.Shape.TOOTH, Direction.NORTH, 4, 2, 9, 12, 14, 16);
        put(Fungus.Shape.TOOTH, Direction.EAST, 0, 2, 4, 7, 14, 12);
        put(Fungus.Shape.TOOTH, Direction.SOUTH, 4, 2, 0, 12, 14, 7);
        put(Fungus.Shape.TOOTH, Direction.WEST, 9, 2, 4, 16, 14, 12);
        put(Fungus.Shape.DOMED_CAP, Direction.UP, 3, 0, 3, 13, 8, 13);
        put(Fungus.Shape.DOMED_CAP, Direction.DOWN, 3, -13, 3, 13, -5, 13);
        put(Fungus.Shape.DOMED_CAP, Direction.NORTH, 3, 3, 6, 13, 11, 16);
        put(Fungus.Shape.DOMED_CAP, Direction.EAST, 0, 3, 3, 10, 11, 13);
        put(Fungus.Shape.DOMED_CAP, Direction.SOUTH, 3, 3, 0, 13, 11, 10);
        put(Fungus.Shape.DOMED_CAP, Direction.WEST, 6, 3, 3, 16, 11, 13);
        put(Fungus.Shape.SPOTTED_CAP, Direction.UP, 3, 0, 3, 13, 9, 13);
        put(Fungus.Shape.SPOTTED_CAP, Direction.DOWN, 3, -13, 3, 13, -4, 13);
        put(Fungus.Shape.SPOTTED_CAP, Direction.NORTH, 3, 3, 6, 13, 12, 16);
        put(Fungus.Shape.SPOTTED_CAP, Direction.EAST, 0, 3, 3, 10, 12, 13);
        put(Fungus.Shape.SPOTTED_CAP, Direction.SOUTH, 3, 3, 0, 13, 12, 10);
        put(Fungus.Shape.SPOTTED_CAP, Direction.WEST, 6, 3, 3, 16, 12, 13);
        put(Fungus.Shape.PARASOL, Direction.UP, 2, 0, 2, 14, 12, 14);
        put(Fungus.Shape.PARASOL, Direction.DOWN, 2, -13, 2, 14, -1, 14);
        put(Fungus.Shape.PARASOL, Direction.NORTH, 2, 3, 4, 14, 15, 16);
        put(Fungus.Shape.PARASOL, Direction.EAST, 0, 3, 2, 12, 15, 14);
        put(Fungus.Shape.PARASOL, Direction.SOUTH, 2, 3, 0, 14, 15, 12);
        put(Fungus.Shape.PARASOL, Direction.WEST, 4, 3, 2, 16, 15, 14);
        put(Fungus.Shape.INK_CAP, Direction.UP, 5, 0, 5, 11, 12, 11);
        put(Fungus.Shape.INK_CAP, Direction.DOWN, 5, -13, 5, 11, -1, 11);
        put(Fungus.Shape.INK_CAP, Direction.NORTH, 5, 3, 10, 11, 15, 16);
        put(Fungus.Shape.INK_CAP, Direction.EAST, 0, 3, 5, 6, 15, 11);
        put(Fungus.Shape.INK_CAP, Direction.SOUTH, 5, 3, 0, 11, 15, 6);
        put(Fungus.Shape.INK_CAP, Direction.WEST, 10, 3, 5, 16, 15, 11);
        put(Fungus.Shape.TUFT, Direction.UP, 4, 0, 5, 12, 11, 12);
        put(Fungus.Shape.TUFT, Direction.DOWN, 4, -13, 5, 12, -2, 12);
        put(Fungus.Shape.TUFT, Direction.NORTH, 4, 3, 9, 12, 14, 16);
        put(Fungus.Shape.TUFT, Direction.EAST, 0, 3, 4, 7, 14, 12);
        put(Fungus.Shape.TUFT, Direction.SOUTH, 4, 3, 0, 12, 14, 7);
        put(Fungus.Shape.TUFT, Direction.WEST, 9, 3, 4, 16, 14, 12);
        put(Fungus.Shape.PUFFBALL, Direction.UP, 4, 0, 4, 12, 7, 12);
        put(Fungus.Shape.PUFFBALL, Direction.DOWN, 4, -13, 4, 12, -6, 12);
        put(Fungus.Shape.PUFFBALL, Direction.NORTH, 4, 3, 8, 12, 10, 16);
        put(Fungus.Shape.PUFFBALL, Direction.EAST, 0, 3, 4, 8, 10, 12);
        put(Fungus.Shape.PUFFBALL, Direction.SOUTH, 4, 3, 0, 12, 10, 8);
        put(Fungus.Shape.PUFFBALL, Direction.WEST, 8, 3, 4, 16, 10, 12);
        put(Fungus.Shape.MOREL, Direction.UP, 5, 0, 5, 11, 12, 11);
        put(Fungus.Shape.MOREL, Direction.DOWN, 5, -13, 5, 11, -1, 11);
        put(Fungus.Shape.MOREL, Direction.NORTH, 5, 3, 10, 11, 15, 16);
        put(Fungus.Shape.MOREL, Direction.EAST, 0, 3, 5, 6, 15, 11);
        put(Fungus.Shape.MOREL, Direction.SOUTH, 5, 3, 0, 11, 15, 6);
        put(Fungus.Shape.MOREL, Direction.WEST, 10, 3, 5, 16, 15, 11);
        put(Fungus.Shape.FUNNEL, Direction.UP, 3, 0, 3, 13, 7, 13);
        put(Fungus.Shape.FUNNEL, Direction.DOWN, 3, -13, 3, 13, -6, 13);
        put(Fungus.Shape.FUNNEL, Direction.NORTH, 3, 3, 6, 13, 10, 16);
        put(Fungus.Shape.FUNNEL, Direction.EAST, 0, 3, 3, 10, 10, 13);
        put(Fungus.Shape.FUNNEL, Direction.SOUTH, 3, 3, 0, 13, 10, 10);
        put(Fungus.Shape.FUNNEL, Direction.WEST, 6, 3, 3, 16, 10, 13);
        put(Fungus.Shape.CLUB, Direction.UP, 4, 0, 6, 12, 12, 9);
        put(Fungus.Shape.CLUB, Direction.DOWN, 4, -13, 6, 12, -1, 9);
        put(Fungus.Shape.CLUB, Direction.NORTH, 4, 3, 13, 12, 15, 16);
        put(Fungus.Shape.CLUB, Direction.EAST, 0, 3, 4, 3, 15, 12);
        put(Fungus.Shape.CLUB, Direction.SOUTH, 4, 3, 0, 12, 15, 3);
        put(Fungus.Shape.CLUB, Direction.WEST, 13, 3, 4, 16, 15, 12);
        put(Fungus.Shape.VEILED_LADY, Direction.UP, 4, 0, 4, 12, 16, 12);
        put(Fungus.Shape.VEILED_LADY, Direction.DOWN, 4, -13, 4, 12, 3, 12);
        put(Fungus.Shape.VEILED_LADY, Direction.NORTH, 4, 0, 8, 12, 16, 16);
        put(Fungus.Shape.VEILED_LADY, Direction.EAST, 0, 0, 4, 8, 16, 12);
        put(Fungus.Shape.VEILED_LADY, Direction.SOUTH, 4, 0, 0, 12, 16, 8);
        put(Fungus.Shape.VEILED_LADY, Direction.WEST, 8, 0, 4, 16, 16, 12);
    }

    static VoxelShape get(Fungus.Shape shape, Direction face) {
        return BOXES.get(shape).get(face);
    }
}
