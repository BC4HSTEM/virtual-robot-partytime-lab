package org.bc4hstem.lab.balls;

/**
 * A ball in the air: gravity plus air drag, in metres and seconds. Field coordinates (x, y) are the
 * simulator's (origin at the field center), z is height above the floor.
 *
 * <p>Drag matters for light, fluffy game pieces: it grows with speed squared, so fast shots fall
 * shorter than the no-air answer from physics class.
 */
public final class Flight {

    public static final double GRAVITY = 9.81;
    private static final double AIR_DENSITY = 1.2;
    private static final double DRAG_COEFFICIENT = 0.5;   // a sphere

    public double x, y, z, vx, vy, vz;
    private final double radius;
    private final double dragPerMetre;     // drag acceleration = dragPerMetre × speed²
    private double time;
    private double peak;

    /**
     * @param speed      launch speed (m/s), along the launch direction
     * @param heading    direction across the field, radians (0 = +x)
     * @param elevation  launch angle above the floor, radians
     * @param carryVx    robot's own velocity, carried by the ball (m/s)
     */
    public Flight(double x, double y, double z, double speed, double heading, double elevation,
                  double carryVx, double carryVy, double radius, double massKg) {
        this.x = x; this.y = y; this.z = z;
        double horizontal = speed * Math.cos(elevation);
        this.vx = horizontal * Math.cos(heading) + carryVx;
        this.vy = horizontal * Math.sin(heading) + carryVy;
        this.vz = speed * Math.sin(elevation);
        this.radius = radius;
        double area = Math.PI * radius * radius;
        this.dragPerMetre = 0.5 * AIR_DENSITY * DRAG_COEFFICIENT * area / massKg;
        this.peak = z;
    }

    public void step(double seconds) {
        int n = Math.max(1, (int) Math.ceil(seconds / 0.002));
        double dt = seconds / n;
        for (int i = 0; i < n && !landed(); i++) {
            double speed = Math.sqrt(vx * vx + vy * vy + vz * vz);
            double k = dragPerMetre * speed;
            vx -= k * vx * dt;
            vy -= k * vy * dt;
            vz -= (GRAVITY + k * vz) * dt;
            x += vx * dt;
            y += vy * dt;
            z += vz * dt;
            time += dt;
            peak = Math.max(peak, z);
        }
    }

    /** Back on the floor. */
    public boolean landed() { return z <= radius && vz <= 0; }

    public double seconds() { return time; }

    public double peakHeight() { return peak; }

    /** Where it lands, flying the whole way from now: {x, y} metres. For plots and tests. */
    public double[] predictLanding() {
        Flight copy = new Flight(this);
        for (int i = 0; i < 10_000 && !copy.landed(); i++) copy.step(0.01);
        return new double[]{copy.x, copy.y};
    }

    private Flight(Flight o) {
        x = o.x; y = o.y; z = o.z; vx = o.vx; vy = o.vy; vz = o.vz;
        radius = o.radius; dragPerMetre = o.dragPerMetre; time = o.time; peak = o.peak;
    }
}
