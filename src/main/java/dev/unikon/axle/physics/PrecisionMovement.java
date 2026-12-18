package dev.unikon.axle.physics;

import dev.unikon.axle.physics.SlidePhysics.Step;
import dev.unikon.axle.physics.SlidePhysics.Vec2;

/** Optional press-driven movement. Event time subdivides simulation time,
 * never lengthens a jump window or multiplies continuous acceleration. */
public final class PrecisionMovement {
    private static final int LIMIT = 64;
    private final int[] events = new int[LIMIT];
    private final float[] angles = new float[LIMIT];
    private final long[] times = new long[LIMIT];
    private int size, held;

    // A separate bounded track keeps even very high FPS from consuming key slots.
    private static final int STEPS = 3;
    private static final int VIEWS = 32;
    private final float[] viewYaw = new float[VIEWS], phase = new float[VIEWS];
    private int views;
    private float previousYaw = Float.NaN, previousPhase;

    public void airFrame(float yaw, float partial) {
        if (!Float.isFinite(yaw) || !Float.isFinite(partial) || partial<0 || partial>1) return;
        if (views>0 && partial<phase[views-1]) views=0;
        int index=views>0 && partial==phase[views-1] ? views-1 : Math.min(views,VIEWS-1);
        viewYaw[index]=yaw;
        phase[index]=partial;
        views=index+1;
    }

    private void clearViews() {
        views=0;
        previousYaw=Float.NaN;
    }

    private static float deltaYaw(float from,float to) {
        float d=(to-from)%360f;
        return d>180 ? d-360 : d< -180 ? d+360 : d;
    }

    private float viewAt(double u,float current) {
        float start=previousPhase, a=previousYaw;
        if (Float.isNaN(a)) { start=0; a=views>0 ? viewYaw[0] : current; }
        for (int i=0;i<views;i++) {
            float end=phase[i], b=viewYaw[i];
            if (end>=u && end>start) return a+deltaYaw(a,b)*(float)((u-start)/(end-start));
            a=b;
            start=end;
        }
        return start>=1 ? a : a+deltaYaw(a,current)*(float)((u-start)/(1-start));
    }

    private void endViews(float yaw) {
        previousYaw=yaw;
        previousPhase=views>0 && viewYaw[views-1]==yaw ? phase[views-1]-1 : 0;
        views=0;
    }
    private long jumpFrame=-1;
    private double glideSpeed;
    private Vec2 departure = Vec2.ZERO;

    // A physical press and release can both occur before KeyboardInput polls.
    private boolean mantleCrouch;
    private long wallWheelTick = -100;

    /** Coalesce wheel detents only during a forward, point-blank takeoff.
     * Key presses and frame-level glide edges have their own paths. */
    public boolean wallWheelRepeat(int tick, boolean pulse, boolean forwardHeld,
                                   boolean grounded, boolean againstWall, boolean attached) {
        if (!forwardHeld || grounded && !pulse || tick - wallWheelTick > 3) wallWheelTick = -100;
        if (!pulse) return false;
        boolean repeat = !grounded && forwardHeld && (againstWall || attached)
                && tick >= wallWheelTick && tick - wallWheelTick <= 3;
        wallWheelTick = repeat || grounded && forwardHeld && againstWall ? tick : -100;
        return repeat;
    }
    public void queueMantleCrouch() { mantleCrouch=true; }
    public boolean consumeMantleCrouch() {
        boolean edge=mantleCrouch;
        mantleCrouch=false;
        return edge; // Eligibility is independent of the stricter Superglide timing.
    }
    private Vec2 glide = Vec2.ZERO;

    public void clearGlide() { mantleCrouch=false; jumpFrame=-1; glide=Vec2.ZERO; }
    public Vec2 glide() { return glide; }

    /** The two edges must be in consecutive rendered frames, even when
     * both land inside a single 50 ms simulation step. */
    public void glideEdge(boolean jumpKey, long frame, int remaining, int keys, float yaw) {
        if (remaining<1 || remaining>3 || glide!=Vec2.ZERO) return;
        if (jumpKey) { jumpFrame=frame; }
        else {
            if (jumpFrame>=0 && frame==jumpFrame+1) glide=AirControl.direction(keys,yaw);
            jumpFrame=-1;
        }
    }
    private long crouchFrame = -10, crouchTime, pressTime;

    /** Track actual ordering even for two inputs inside a 50 ms tick. */
    public void movementEdge(boolean jumpKey,long currentFrame,long now) {
        if (!jumpKey) {
            crouchFrame = currentFrame;
            crouchTime = now;
            pressTime = 0;
        } else if (currentFrame > crouchFrame && now > crouchTime && now-crouchTime <= 50_000_000L)
            pressTime = now;
    }

    public double slideFraction(long now) {
        if (pressTime == 0 || now-pressTime > 70_000_000L) return 0;
        double dt = (pressTime-crouchTime)*1e-9;
        pressTime = 0;
        return dt;
    }

    // A jump key and the following strafe can arrive between the same two
    // 20 Hz polls. The mask at the jump is the baseline, not the last poll.
    private int firstAfterJump = -1, jumpMask;
    private float jumpYaw;
    private long jumpNanos;

    public void markJump(int mask, float yaw, long now) {
        firstAfterJump = size;
        jumpMask = mask;
        jumpYaw = yaw;
        jumpNanos = now;
    }

    private boolean freshJump(long now) {
        return firstAfterJump >= 0 && firstAfterJump <= size && now >= jumpNanos
                && now - jumpNanos <= 100_000_000L;
    }

    public Vec2 impulseDirection(Vec2 fallback, long now) {
        return freshJump(now) ? AirControl.direction(jumpMask, jumpYaw) : fallback;
    }

    public void launchFromInput(int tick, int mask, long now) {
        if (!freshJump(now)) {
            launch(tick, mask, now);
            return;
        }
        int from = firstAfterJump, count = size - from;
        launch(tick, jumpMask, jumpNanos);
        // Drop all edges that belonged to the previous action.
        if (count > 0) {
            System.arraycopy(events, from, events, 0, count);
            System.arraycopy(angles, from, angles, 0, count);
            System.arraycopy(times, from, times, 0, count);
            size = count;
        }
    }

    private long boundary;
    private int launchTick = Integer.MIN_VALUE;
    private double wheel;
    private long lastScroll;
    public boolean forward, jump;

    public void reset(int mask, long now) {
        clearViews();
        size = 0;
        held = mask;
        firstAfterJump = -1;
        boundary = now;
        launchTick = Integer.MIN_VALUE;
        glideSpeed = 0;
        departure = Vec2.ZERO;
        forward = jump = false;
    }

    public void launch(int tick, int mask, long now) {
        reset(mask,now);
        launchTick = tick;
    }

    /** Keep the steering window usable even for high custom launch speeds. */
    public void glideDeparture(double speed) { glideSpeed=speed; }

    public void wallDeparture(Vec2 normal) { departure = normal; }

    private boolean pushingIntoWall(int keys, float yaw, int tick) {
        // Suppress only a straight re-press into the original face. Tangential
        // strafes and a view turned away keep their normal authority.
        return keys == 1 && departure != Vec2.ZERO && (long)tick-launchTick <= 4
                && AirControl.direction(keys,yaw).dot(departure) < -.94;
    }

    private void add(int mask, float yaw, long now) {
        if (size >= LIMIT) return;
        events[size] = mask;
        angles[size] = yaw;
        times[size++] = now;
    }

    public void sample(int mask, float yaw, long now) {
        if (mask != (size == 0 ? held : events[size-1] & 15)) add(mask,yaw,now);
    }

    /** One pulse per physical detent. Accumulate fractional trackpad input.
     * Bit 4 denotes a forward pulse over the physical key mask. */
    public boolean scroll(double dy, int physical, float yaw, long now) {
        if (!Double.isFinite(dy) || dy == 0) return false;
        if (now-lastScroll > 200_000_000L || wheel*dy < 0) wheel = 0;
        lastScroll = now;
        wheel += Math.clamp(dy,-LIMIT,LIMIT);
        int ticks = (int)wheel;
        wheel -= ticks;
        if (ticks < 0) {
            jump = true;
            return true; // Only a new whole detent can create a glide edge.
        }
        if (ticks == 0 || (physical & 1) != 0) return false;
        forward = true;
        sample(physical,yaw,now);
        for (int i=0; i<ticks && size<LIMIT; i++) add(physical|16,yaw,now);
        return false;
    }

    public boolean fresh(long now) { return now-lastScroll <= 125_000_000L; }
    public void clearPulses() { forward = jump = false; }
    public void cancel() {
        clearViews();
        wallWheelTick = -100;
        clearGlide();
        firstAfterJump = -1;
        size = 0;
        crouchTime = pressTime = 0;
        wheel = 0;
        clearPulses();
    }

    // S21 R5Flowstate, sessions 2-3 and 7 (ixbh/ApexRuntime, sheets/constants.tsv).
    // Use the 60 Hz reference command for the press budget, independent of render
    // rate. Continuous acceleration is integrated over the real 50 ms MC tick.
    private static final double AIR_DRIVE = 2.48 * 199.525 / 299;
    private static final double AIR_PROJECTION = 70.0 / 299;
    private static final double PRESS_STRENGTH = .70;
    // Separate measured quantities: angular blend and maximum velocity delta.
    private static final double PRESS_LIMIT = .70 + AIR_DRIVE * (.05 / STEPS);
    private static final double FULL_UNTIL = .196;
    private static final double WINDOW = .50;

    public static Vec2 press(Vec2 v, int mask, float yaw, double age, double sprint) {
        return press(v,mask,yaw,age,sprint,0);
    }

    private static Vec2 press(Vec2 v, int mask, float yaw, double age, double sprint, double glideSpeed) {
        if (age<0 || age>=WINDOW || sprint<=0) return v;
        double speed=v.length();
        if (speed<1e-6 || speed>Math.max(sprint*(1100.0/299),glideSpeed+1e-6)) return v;
        Vec2 d=AirControl.direction(mask,yaw);
        if (d.equals(Vec2.ZERO)) return v;
        double fade=Math.min(1,(WINDOW-age)/(WINDOW-FULL_UNTIL));
        return redirect(v,d,speed,PRESS_STRENGTH*fade,PRESS_LIMIT*sprint);
    }

    /** R5 S21 sessions 6 and 7. Limit the difference between two velocities
     * along its own line. The desired velocity has the incoming magnitude.
     * A large change therefore costs speed, even when the wish is sideways. */
    static Vec2 redirect(Vec2 v, Vec2 wish, double speed, double strength, double maxDelta) {
        double x=v.x()*(1-strength)+wish.x()*speed*strength;
        double z=v.z()*(1-strength)+wish.z()*speed*strength;
        double len=Math.hypot(x,z);
        if (len<=1e-9*speed) return v; // Opposite directions at exactly half strength.
        double scale=speed/len;
        double dx=x*scale-v.x(), dz=z*scale-v.z();
        double delta=Math.hypot(dx,dz);
        if (delta<=maxDelta) return new Vec2(x*scale,z*scale);
        double fraction=maxDelta/delta;
        return new Vec2(v.x()+dx*fraction,v.z()+dz*fraction);
    }

    public Vec2 flight(Vec2 v, int mask, float yaw, int tick, long now, double sprint) {
        return flight(v,mask,yaw,tick,now,sprint,true);
    }

    /** One simulation tick always receives exactly 50 ms. A press consumes
     * its own reference step, not the rest of the tick. Releasing a key
     * changes the held axis without synthesizing another impulse. */
    public Vec2 flight(Vec2 v, int mask, float yaw, int tick, long now, double sprint, boolean presses) {
        return flightStep(v, mask, yaw, tick, now, sprint, presses).velocity();
    }

    /** Integrate displacement at the time of each turn. Collision still uses
     * a single move per tick, with the final velocity carried into the next. */
    public Step flightStep(Vec2 v, int mask, float yaw, int tick, long now, double sprint, boolean presses) {
        firstAfterJump = -1;
        double dx = 0, dz = 0;
        long span=now-boundary;
        boolean firstPress = true;
        if (span<=0 || span>250_000_000L) {
            clearViews();
            size=0;
            held=mask;
        }
        sample(mask,yaw,now);
        int steps=views==0 ? 1 : STEPS;
        int i=0;
        double dt=.05/steps;
        double age=((long)tick-launchTick)*.05;
        for (int step=0;step<steps;step++) {
            double mid=(step+.5)/steps;
            double cursor = (double) step / steps;
            boolean redirected=false, tapped=false;
            int axis=held;
            while (i<size) {
                double fraction=Math.clamp((times[i]-boundary)/(double)Math.max(1L,span),0,1);
                if (tick==launchTick) fraction=Math.min(fraction, (times[i]-boundary)*2e-8);
                if (step+1<steps && fraction*steps>=step+1) break;
                int next=events[i]&15;
                boolean pulse=presses && (events[i]&16)!=0;
                if (presses && (pulse || (next & ~held)!=0)) {
                    // Only axes down at this edge contribute. A wheel detent
                    // adds forward once, without changing the physical mask.
                    int keys=pulse ? next|1 : next;
                    if (!pushingIntoWall(keys,angles[i],tick)) {
                        double at = tick==launchTick ? fraction*.05 : age-(1-fraction)*.05;
                        Vec2 turn=press(v,keys,angles[i],at,sprint,glideSpeed);
                        // The input was collected BEFORE this physics step. A single
                        // held press should affect this move even at the poll boundary.
                        // Preserve intra-tick paths for taps, multiple turns and wheel.
                        if (firstPress && !pulse && i==size-1 && tick!=launchTick
                                && next==mask && turn!=v) {
                            dx = turn.x()*fraction;
                            dz = turn.z()*fraction;
                        } else {
                            dx += v.x() * (fraction-cursor);
                            dz += v.z() * (fraction-cursor);
                        }
                        firstPress = false;
                        cursor = fraction;
                        redirected |= turn!=v;
                        v=turn;
                        tapped |= pulse;
                    }
                }
                if (fraction<=mid) axis=next;
                held=next;
                i++;
            }
            if (steps==1) axis=mask;
            if (tapped) axis|=1;
            if (!redirected && tick!=launchTick && sprint>0 && axis!=0) {
                float heading=steps==1 ? yaw : viewAt(mid,yaw);
                if (!pushingIntoWall(axis,heading,tick))
                    v=SlidePhysics.airAccelerate(v,AirControl.direction(axis,heading),sprint,
                            AIR_PROJECTION*sprint,AIR_DRIVE,dt);
            }
            double rest = (step+1.0)/steps - cursor;
            dx += v.x() * rest;
            dz += v.z() * rest;
        }
        endViews(yaw);
        boundary=now;
        size=0;
        held=mask;
        return new Step(v,new Vec2(dx*.05,dz*.05));
    }

    public static Vec2 strafe(Vec2 v, int mask, float yaw, double sprint) {
        Vec2 d=AirControl.direction(mask,yaw);
        return SlidePhysics.airAccelerate(v,d,sprint,AIR_PROJECTION*sprint,AIR_DRIVE,.05);
    }

    public static double takeoffSpeed(boolean glide, double sprint, double configured) {
        // 540 HU/s includes the vertical component. The horizontal exit is 460.
        return glide ? sprint * 460 / 299 : Math.min(configured, sprint * 1.3);
    }

    /** Fatigue scales height, not speed. The first grounded input is at
     * age zero. Leaving a ledge, mantling and passive drops clear the flag. */
    public static double jumpScale(boolean fatigued, long groundTicks, boolean sliding) {
        double recovery = Math.clamp((groundTicks*.05-.15)/.60,0.,1.);
        double low = 16.3/56;
        double height = fatigued ? low+(1-low)*recovery : 1;
        return Math.sqrt(height)*(sliding ? .944 : 1.0);
    }

    /** Estimate equivalent free-fall height from the final approach, not the
     * fastest point of a fall that might since have been broken by climbing. */
    public static double fallStun(double impact, double gravity) {
        if (impact <= 0 || gravity <= 0) return 0;
        double height = impact*impact / (2*gravity);
        double fraction = Math.clamp((height-7.6)/12.7, 0., 1.);
        return fraction*fraction;
    }

    public static Vec2 repeatHop(Vec2 v, double sprint) {
        double speed=v.length();
        if (speed<=sprint || sprint<=0) return v;
        return v.scale(Math.max(sprint,speed-sprint*100/299)/speed);
    }

    /**
     * KeyboardInput exposes only the last mask. Integrate completed intermediate
     * states (a tap, overlap or reversal gap) before spending the remaining
     * time on that final mask. A single edge keeps the normal immediate response.
     * The caller resets the queue before any air or wall action can reuse it.
     */
    public Step groundInput(Vec2 incoming, Vec2 wish, double target, double sprint,
                            double traction, double friction, double dt, int steps,
                            int mask, long now) {
        if (size<2 || size>=LIMIT || events[size-1]!=mask
                || now<times[size-1] || now-times[0]>125_000_000L || times[0]<boundary
                || sprint<=0 || dt<=0 || steps<=0
                || (mask==0 && target>0) || (mask!=0 && target<=0 && AirControl.direction(mask,0).length()>0))
            return ground(incoming,wish,target,sprint,traction,friction,dt,steps);
        // Wheel events already have a dedicated path. Do not count them twice.
        for (int i=0;i<size;i++) if ((events[i]&16)!=0)
            return ground(incoming,wish,target,sprint,traction,friction,dt,steps);
        double left=dt, h=dt/steps;
        double speedLimit=target>0 ? target : sprint*199.525/299;
        HorizontalIntegrator motion=new HorizontalIntegrator(incoming);
        for (int i=0;i<size-1 && left>0;i++) {
            double duration=Math.min(left,(times[i+1]-times[i])*1e-9);
            if (duration<=0) continue;
            Vec2 axis=AirControl.direction(events[i],angles[i]);
            advanceGround(motion,axis,speedLimit,sprint,traction,friction,duration,h);
            left-=duration;
        }
        if (left>0) advanceGround(motion,wish,target,sprint,traction,friction,left,h);
        return motion.result();
    }

    /** The single launch impulse uses ground contact at takeoff only. Do
     * not run the walking speed curve or brake an airborne direction change. */
    public static Step takeoff(Vec2 wish, double target, double sprint, double traction, double dt, int steps) {
        double impulse = Math.min(target,3000.0*sprint/299*traction*dt);
        Vec2 velocity = wish.scale(impulse);
        return new Step(velocity, velocity.scale(.5*dt*(1+1.0/steps)));
    }

    /** Piecewise net acceleration, normalized to the pack sprint speed.
     * Walk and sprint share the same initial drive. */
    public static Step ground(Vec2 incoming, Vec2 wish, double target, double sprint,
                              double traction, double friction, double dt, int steps) {
        if (sprint<=0) return SlidePhysics.coastInAir(incoming,dt);
        HorizontalIntegrator motion=new HorizontalIntegrator(incoming);
        advanceGround(motion,wish,target,sprint,traction,friction,dt,dt/steps);
        return motion.result();
    }

    private static void advanceGround(HorizontalIntegrator motion, Vec2 wish, double target,
                                      double sprint, double traction, double friction, double dt, double step) {
        double unit=sprint/299;
        // Keep the same sampling grid as a held key. Rescaling all substeps
        // after a new boundary would make some longer taps travel less.
        for (double left=dt;left>1e-12;left-=step) {
            double h=Math.min(left,step);
            double speed=motion.speed();
            // Faster short runs for MC. Preserve the initial kick, walk/sprint
            // breakpoints and unmodified release braking in both modes.
            double drive=speed<.72*199.525*unit ? 3000 : speed<199.525*unit ? 725 : 210;
            double drag=Math.min(speed,1250*unit*friction*h);
            motion.cap(speed-drag);
            if (target>0 && wish.length()>0) {
                motion.accelerate(wish,target,-1,(drive*unit*traction*h+drag)/(target*h),h);
                motion.cap(Math.max(target,speed-drag));
            }
            motion.advance(h);
        }
    }
}
