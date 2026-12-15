package dev.unikon.axle.client;

/** Per-part deformation, copied with the vanilla pose into armor and skin layers. */
public interface KneeJoint {
    java.util.List<net.minecraft.client.model.geom.ModelPart.Cube> axle$armCubes();
    float axle$knee();
    void axle$knee(float radians);
}
