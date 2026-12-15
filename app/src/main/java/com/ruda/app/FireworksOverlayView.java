package com.ruda.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * Lightweight full-screen fireworks drawn with the Android Canvas API.
 */
final class FireworksOverlayView extends View {
    private static final long SHOW_DURATION_MS = 7000;
    private static final float MAX_FRAME_SECONDS = 0.05f;
    private static final int[][] COLOR_PALETTES = {
            {0xFFFF2442, 0xFFFF6B81, 0xFFFFD166, 0xFFFFFFFF},
            {0xFF4CC9F0, 0xFF4895EF, 0xFFB8E7FF, 0xFFFFFFFF},
            {0xFFFFD166, 0xFFFF9F1C, 0xFFFFF3B0, 0xFFFFFFFF},
            {0xFFF72585, 0xFFB5179E, 0xFF7209B7, 0xFFFFA6D9}
    };

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Random random = new Random();
    private final List<Particle> particles = new ArrayList<>();
    private final List<Burst> bursts = new ArrayList<>();
    private final float density;

    private long startedAt;
    private long lastFrameAt;
    private int nextBurstIndex;
    private boolean running;

    FireworksOverlayView(Context context) {
        this(context, null);
    }

    FireworksOverlayView(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = getResources().getDisplayMetrics().density;
        setBackgroundColor(Color.TRANSPARENT);
        setClickable(false);
        setFocusable(false);
        setVisibility(GONE);
    }

    void launch() {
        particles.clear();
        bursts.clear();
        addBurst(0, 0.50f, 0.48f, 92);
        addBurst(280, 0.27f, 0.32f, 70);
        addBurst(590, 0.73f, 0.30f, 78);
        addBurst(940, 0.38f, 0.57f, 76);
        addBurst(1320, 0.64f, 0.55f, 88);
        addBurst(1780, 0.50f, 0.24f, 72);
        addBurst(2240, 0.22f, 0.47f, 68);
        addBurst(2700, 0.78f, 0.45f, 74);

        nextBurstIndex = 0;
        startedAt = SystemClock.uptimeMillis();
        lastFrameAt = startedAt;
        running = true;
        setVisibility(VISIBLE);
        bringToFront();
        postInvalidateOnAnimation();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (!running) {
            return;
        }

        long now = SystemClock.uptimeMillis();
        update(now);
        drawParticles(canvas);

        if (running) {
            postInvalidateOnAnimation();
        }
    }

    private void update(long now) {
        long elapsed = now - startedAt;
        while (nextBurstIndex < bursts.size()
                && elapsed >= bursts.get(nextBurstIndex).delayMs) {
            spawnBurst(bursts.get(nextBurstIndex++));
        }

        float seconds = Math.min(MAX_FRAME_SECONDS,
                Math.max(0f, (now - lastFrameAt) / 1000f));
        lastFrameAt = now;

        Iterator<Particle> iterator = particles.iterator();
        while (iterator.hasNext()) {
            Particle particle = iterator.next();
            particle.ageMs += seconds * 1000f;
            if (particle.ageMs >= particle.lifeMs) {
                iterator.remove();
                continue;
            }
            particle.previousX = particle.x;
            particle.previousY = particle.y;
            particle.vx *= 0.992f;
            particle.vy = particle.vy * 0.992f + particle.gravity * seconds;
            particle.x += particle.vx * seconds;
            particle.y += particle.vy * seconds;
        }

        if (elapsed >= SHOW_DURATION_MS
                && nextBurstIndex >= bursts.size()
                && particles.isEmpty()) {
            finishAnimation();
        }
    }

    private void drawParticles(Canvas canvas) {
        float baseStroke = Math.max(1f, 1.35f * density);
        for (Particle particle : particles) {
            float progress = particle.ageMs / particle.lifeMs;
            float fade = progress < 0.62f
                    ? 1f
                    : Math.max(0f, (1f - progress) / 0.38f);
            int alpha = Math.round(255f * fade);
            int color = Color.argb(alpha,
                    Color.red(particle.color),
                    Color.green(particle.color),
                    Color.blue(particle.color));

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(baseStroke * (0.7f + fade * 0.8f));
            paint.setColor(color);
            canvas.drawLine(particle.previousX, particle.previousY,
                    particle.x, particle.y, paint);

            paint.setStyle(Paint.Style.FILL);
            paint.setColor(color);
            float radius = particle.radius * (0.45f + fade * 0.55f);
            canvas.drawCircle(particle.x, particle.y, radius, paint);

            if (particle.ageMs < 420f) {
                paint.setColor(Color.argb(Math.round(alpha * 0.18f),
                        Color.red(particle.color),
                        Color.green(particle.color),
                        Color.blue(particle.color)));
                canvas.drawCircle(particle.x, particle.y, radius * 3.8f, paint);
            }
        }
    }

    private void addBurst(long delayMs, float xRatio, float yRatio, int particleCount) {
        int paletteIndex = bursts.size() % COLOR_PALETTES.length;
        bursts.add(new Burst(delayMs, xRatio, yRatio, particleCount, paletteIndex));
    }

    private void spawnBurst(Burst burst) {
        float centerX = getWidth() * burst.xRatio;
        float centerY = getHeight() * burst.yRatio;
        int[] palette = COLOR_PALETTES[burst.paletteIndex];
        for (int i = 0; i < burst.particleCount; i++) {
            double angle = (Math.PI * 2d * i / burst.particleCount)
                    + (random.nextDouble() - 0.5d) * 0.10d;
            float speed = (78f + random.nextFloat() * 118f) * density;
            float radius = (1.3f + random.nextFloat() * 1.7f) * density;
            float lifeMs = 1050f + random.nextFloat() * 820f;
            int color = palette[random.nextInt(palette.length)];
            particles.add(new Particle(centerX, centerY, angle, speed, radius,
                    lifeMs, 54f * density, color));
        }

        // A bright center flash makes each explosion read clearly.
        for (int i = 0; i < 18; i++) {
            double angle = Math.PI * 2d * i / 18d;
            particles.add(new Particle(centerX, centerY, angle,
                    38f * density, 1.3f * density, 340f, 0f, Color.WHITE));
        }
    }

    private void finishAnimation() {
        running = false;
        particles.clear();
        setVisibility(GONE);
        invalidate();
    }

    @Override
    protected void onDetachedFromWindow() {
        running = false;
        particles.clear();
        bursts.clear();
        super.onDetachedFromWindow();
    }

    private static final class Burst {
        final long delayMs;
        final float xRatio;
        final float yRatio;
        final int particleCount;
        final int paletteIndex;

        Burst(long delayMs, float xRatio, float yRatio,
              int particleCount, int paletteIndex) {
            this.delayMs = delayMs;
            this.xRatio = xRatio;
            this.yRatio = yRatio;
            this.particleCount = particleCount;
            this.paletteIndex = paletteIndex;
        }
    }

    private static final class Particle {
        float x;
        float y;
        float previousX;
        float previousY;
        float vx;
        float vy;
        final float gravity;
        final float radius;
        final float lifeMs;
        final int color;
        float ageMs;

        Particle(float x, float y, double angle, float speed, float radius,
                 float lifeMs, float gravity, int color) {
            this.x = x;
            this.y = y;
            this.previousX = x;
            this.previousY = y;
            this.vx = (float) Math.cos(angle) * speed;
            this.vy = (float) Math.sin(angle) * speed;
            this.radius = radius;
            this.lifeMs = lifeMs;
            this.gravity = gravity;
            this.color = color;
        }
    }
}
