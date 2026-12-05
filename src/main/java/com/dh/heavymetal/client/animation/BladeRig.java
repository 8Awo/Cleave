package com.dh.heavymetal.client.animation;

import org.joml.Vector3f;

public record BladeRig(float[] base, float[] tip) {
    public record Segment(Vector3f base, Vector3f tip) {
        public float length() {
            return base.distance(tip);
        }
    }

    public Segment sample(ViewmodelAnimation.Pose pose) {
        return new Segment(transform(base, pose), transform(tip, pose));
    }

    private static Vector3f transform(float[] point, ViewmodelAnimation.Pose pose) {
        return new Vector3f(point[0], point[1], point[2])
                .rotate(pose.rotation())
                .add(pose.position());
    }

    public Segment sampleReference(ViewmodelAnimation.Pose pose) {
        Segment segment = sample(pose);

        return new Segment(toReference(segment.base(), pose), toReference(segment.tip(), pose));
    }

    private static Vector3f toReference(Vector3f point, ViewmodelAnimation.Pose pose) {
        return new Vector3f(point)
                .rotate(pose.cameraRotation())
                .add(pose.cameraPosition());
    }
}
