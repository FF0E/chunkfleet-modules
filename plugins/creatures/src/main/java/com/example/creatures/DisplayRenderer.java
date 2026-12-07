package com.example.creatures;

import com.example.creatures.core.Mat4;
import com.example.creatures.core.Quat;
import com.example.creatures.core.Rig;
import com.example.creatures.core.Vec3;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Draws a rig with displays that all ride one invisible root display at the body. The client moves passengers with
 * their vehicle, so a walking creature costs one move packet for the root plus one metadata packet per display that
 * changed, sent once per update interval while the client interpolates in between. Displays that did not change send
 * nothing, so a creature standing still is silent.
 *
 * <p>A part drawn by an item from the resource pack is one item display, whose updates carry only its translation and
 * rotation; pieces the item cannot draw are block displays, whose updates carry a whole matrix.
 */
final class DisplayRenderer {

    private static final float EPSILON = 1e-4f;
    private static final double ROOT_EPSILON = 1e-3;
    /** Item displays turn their model half a turn about Y; this turns it back. */
    private static final Quaternionf HALF_TURN = new Quaternionf(0, 1, 0, 0);

    private final BlockDisplay root;
    private final Location rootLocation;
    private final Display[] displays;
    private final CreatureType.Part[] parts;
    private final double[][] matrices; // a block display's piece matrix, or null for an item display
    private final float[][] sent;
    private final float[] scratch = new float[16];

    DisplayRenderer(CreatureType type, Rig rig, World world, int interval) {
        List<CreatureType.Part> slotParts = new ArrayList<>();
        List<CreatureType.Piece> slotPieces = new ArrayList<>();
        for (CreatureType.Part part : type.parts()) {
            if (part.item() != null) {
                slotParts.add(part);
                slotPieces.add(null);
            }
            for (CreatureType.Piece piece : part.pieces()) {
                slotParts.add(part);
                slotPieces.add(piece);
            }
        }

        int count = slotParts.size();
        displays = new Display[count];
        parts = slotParts.toArray(new CreatureType.Part[0]);
        matrices = new double[count][];
        sent = new float[count][16];

        Vec3 body = rig.bodyPosition();
        rootLocation = new Location(world, body.x(), body.y(), body.z());
        root = world.spawn(rootLocation, BlockDisplay.class, d -> {
            d.setPersistent(false);
            d.setTeleportDuration(interval);
        });
        for (int i = 0; i < count; i++) {
            CreatureType.Piece piece = slotPieces.get(i);
            matrices[i] = piece == null ? null : piece.matrix();
            transform(i, rig, sent[i]);
            if (piece == null) {
                CreatureType.Part part = parts[i];
                ItemStack item = ItemStack.of(Material.PAPER);
                item.editMeta(meta -> meta.setItemModel(part.item()));
                Transformation initial = itemTransformation(part, sent[i]);
                displays[i] = world.spawn(rootLocation, ItemDisplay.class, d -> {
                    d.setPersistent(false);
                    d.setItemStack(item);
                    d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
                    d.setTransformation(initial);
                    d.setInterpolationDuration(interval);
                });
            } else {
                Matrix4f initial = matrix(sent[i]);
                displays[i] = world.spawn(rootLocation, BlockDisplay.class, d -> {
                    d.setPersistent(false);
                    d.setBlock(piece.block());
                    if (piece.brightness() != null) d.setBrightness(piece.brightness());
                    d.setTransformationMatrix(initial);
                    d.setInterpolationDuration(interval);
                });
            }
            root.addPassenger(displays[i]);
        }
    }

    /** The display every other rides; the players tracking it are the ones who receive the others. */
    BlockDisplay root() {
        return root;
    }

    /**
     * Moves the root and, if {@code parts}, sends the displays that changed. Returns how many entity updates that made.
     * The root moves even when the parts are skipped: players are tracked by the root, so a root left behind would
     * never be tracked by the players the creature walks towards.
     */
    int update(Rig rig, boolean parts) {
        int updates = 0;
        Vec3 body = rig.bodyPosition();
        if (Math.abs(body.x() - rootLocation.getX()) > ROOT_EPSILON || Math.abs(body.y() - rootLocation.getY()) > ROOT_EPSILON
                || Math.abs(body.z() - rootLocation.getZ()) > ROOT_EPSILON) {
            rootLocation.setX(body.x());
            rootLocation.setY(body.y());
            rootLocation.setZ(body.z());
            root.teleport(rootLocation); // since 1.21.10 a teleport keeps the passengers
            updates++;
        }
        if (!parts) return updates;
        for (int i = 0; i < displays.length; i++) {
            transform(i, rig, scratch);
            if (!changed(scratch, sent[i], matrices[i] == null ? 7 : 12)) continue;
            System.arraycopy(scratch, 0, sent[i], 0, 16);
            if (matrices[i] == null) {
                displays[i].setTransformation(itemTransformation(this.parts[i], scratch));
            } else {
                displays[i].setTransformationMatrix(matrix(scratch));
            }
            displays[i].setInterpolationDelay(0);
            updates++;
        }
        return updates;
    }

    void remove() {
        for (Display display : displays) display.remove();
        root.remove();
    }

    /**
     * Where display i goes relative to the root. A block display gets its piece's matrix placed on its body part (16
     * values, row major); an item display gets the part's offset and rotation (7 values: x, y, z, then the quaternion).
     */
    private void transform(int i, Rig rig, float[] out) {
        CreatureType.Part part = parts[i];
        Vec3 origin = new Vec3(rootLocation.getX(), rootLocation.getY(), rootLocation.getZ());
        Vec3 offset = (part.leg() < 0 ? rig.bodyPosition() : rig.joint(part.leg(), part.segment())).sub(origin);
        Quat rotation = part.leg() < 0 ? rig.bodyRotation() : rig.segmentRotation(part.leg(), part.segment());
        if (matrices[i] != null) {
            Mat4.compose(offset, rotation, matrices[i], out);
            return;
        }
        // q and -q are the same rotation; keep the sign of the last one sent so an unchanged part stays unchanged
        float sign = rotation.x() * sent[i][3] + rotation.y() * sent[i][4] + rotation.z() * sent[i][5] + rotation.w() * sent[i][6] < 0 ? -1 : 1;
        out[0] = (float) offset.x();
        out[1] = (float) offset.y();
        out[2] = (float) offset.z();
        out[3] = sign * (float) rotation.x();
        out[4] = sign * (float) rotation.y();
        out[5] = sign * (float) rotation.z();
        out[6] = sign * (float) rotation.w();
    }

    /** Translation and rotation change as the part moves; the stretch and the half turn stay, so they are sent once. */
    private static Transformation itemTransformation(CreatureType.Part part, float[] t) {
        return new Transformation(new Vector3f(t[0], t[1], t[2]), new Quaternionf(t[3], t[4], t[5], t[6]), part.scale(), HALF_TURN);
    }

    private static boolean changed(float[] a, float[] b, int count) {
        for (int i = 0; i < count; i++) {
            if (Math.abs(a[i] - b[i]) > EPSILON) return true;
        }
        return false;
    }

    /** JOML takes the values column by column; ours are row by row. */
    private static Matrix4f matrix(float[] m) {
        return new Matrix4f(m[0], m[4], m[8], m[12], m[1], m[5], m[9], m[13], m[2], m[6], m[10], m[14], m[3], m[7], m[11], m[15]);
    }
}
