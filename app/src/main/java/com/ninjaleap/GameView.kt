package com.ninjaleap

import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.View
import kotlin.math.*
import kotlin.random.Random

private const val GROUND = 280f
private const val LEVELS = 24

enum class AI { WALK, HOP, SHOOT, CHARGE, GUARD, BOSS }
enum class Kind(val res: Int, val h: Float, val hp: Int, val speed: Float, val points: Int, val ai: AI) {
    CHICK(R.drawable.chick, 42f, 1, 60f, 50, AI.WALK),
    CHAMELEON(R.drawable.cham, 50f, 2, 40f, 80, AI.HOP),
    TURTLE(R.drawable.turtle, 56f, 4, 28f, 140, AI.WALK),
    SHADOW(R.drawable.shadow, 46f, 2, 30f, 120, AI.SHOOT),
    ROOSTER(R.drawable.rooster, 60f, 2, 55f, 100, AI.CHARGE),
    RABBIT(R.drawable.rabbit, 54f, 1, 70f, 90, AI.HOP),
    TIGER(R.drawable.tiger, 58f, 3, 65f, 150, AI.WALK),
    KNIFE(R.drawable.knife, 62f, 2, 95f, 160, AI.WALK),
    FANS(R.drawable.fans, 64f, 3, 30f, 180, AI.SHOOT),
    CLEAVER(R.drawable.cleaver, 62f, 3, 60f, 200, AI.CHARGE),
    MASTER(R.drawable.master, 68f, 3, 45f, 250, AI.GUARD),
    LION(R.drawable.lion, 112f, 12, 55f, 500, AI.BOSS),
    BRUTE(R.drawable.brute, 120f, 18, 65f, 900, AI.BOSS),
    KING(R.drawable.rooster, 130f, 24, 75f, 2000, AI.BOSS)
}
// منصة طائرة: range > 0 تعني أنها تتحرك أفقياً
class Plat(val base: Float, val y: Float, val wide: Float, val range: Float) { var x = base; var dx = 0f }
class Enemy(var x: Float, val min: Float, val max: Float, val kind: Kind) {
    var hp = kind.hp
    var dir = -1f
    var flash = 0f
    var y = GROUND
    var vy = 0f
    var timer = 1.5f
    var charge = 0f
    var tired = 0f
    var swing = 0f
    var moving = false
}
class Star(var x: Float, val y: Float, val vx: Float, var life: Float = 3f)
class Bullet(var x: Float, val y: Float, val vx: Float, var life: Float = 1.1f)
class Bolt(val x: Float, val phase: Float)
class Particle(var x: Float, var y: Float, var vx: Float, var vy: Float, var life: Float, val color: Int)
enum class State { MENU, MAP, SETTINGS, PLAY, PAUSE, WON, LOST }

class GameView(context: Context) : View(context) {
    val sound = Sound(context)
    private val prefs = context.getSharedPreferences("save", 0)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var state = State.MENU
    private var level = prefs.getInt("level", 1)
    private var unlocked = prefs.getInt("unlocked", prefs.getInt("level", 1))
    private var heroId = prefs.getInt("hero", 0)
    private val plats = mutableListOf<Plat>()
    private val saws = mutableListOf<Float>()
    private val springs = mutableListOf<Float>()
    private val hearts = mutableListOf<PointF>()
    private val bullets = mutableListOf<Bullet>()
    private val bolts = mutableListOf<Bolt>()
    private var reload = 0f
    private var coyote = 0f
    private var buffer = 0f
    private var playerName = prefs.getString("name", "") ?: ""
    private var check = 0f
    private var checked = false
    private var w = 640f
    private var s = 1f
    private var last = 0L

    private val ground = mutableListOf<Pair<Float, Float>>()
    private val spikes = mutableListOf<Float>()
    private val enemies = mutableListOf<Enemy>()
    private val coins = mutableListOf<PointF>()
    private val stars = mutableListOf<Star>()
    private val fx = mutableListOf<Particle>()
    private var end = 0f
    private fun img(id: Int) = BitmapFactory.decodeResource(resources, id, BitmapFactory.Options().apply { inScaled = false })
    private val backs by lazy { intArrayOf(R.drawable.bg1, R.drawable.bg2, R.drawable.bg3, R.drawable.bg4, R.drawable.bg5, R.drawable.bg6, R.drawable.bg7, R.drawable.bg8, R.drawable.bg9, R.drawable.bg10, R.drawable.bg11, R.drawable.bg12, R.drawable.bg13, R.drawable.bg14, R.drawable.bg15).map { img(it) } }
    // إطارات الحركة: 0 وقوف، 1-3 جري، 4 قفز، 5 سقوط، 6 هجوم، 7 اندفاع، 8 إصابة، 9 فوز
    private fun frames(n: String) = List(10) { img(resources.getIdentifier("${n}_$it", "drawable", context.packageName)) }
    private val anims by lazy {
        mapOf(R.drawable.hero to "hero", R.drawable.kitten to "kitten", R.drawable.wtiger to "wtiger",
            R.drawable.rooster to "rooster", R.drawable.rabbit to "rabbit", R.drawable.knife to "knife",
            R.drawable.cleaver to "cleaver", R.drawable.master to "master",
            R.drawable.chick to "chick", R.drawable.turtle to "turtle", R.drawable.cham to "cham", R.drawable.lion to "lion",
            R.drawable.rover to "rover", R.drawable.flame to "flame", R.drawable.shino to "shino").mapValues { frames(it.value) }
    }
    private val heroes by lazy { listOf(R.drawable.hero, R.drawable.kitten, R.drawable.wtiger, R.drawable.rover, R.drawable.flame, R.drawable.shino).map { anims.getValue(it) } }

    // يحافظ على نفس مقياس الرسم لكل إطارات الشخصية
    private fun pose(c: Canvas, f: List<Bitmap>, i: Int, cx: Float, foot: Float, h: Float, dir: Float) =
        sprite(c, f[i], cx, foot, h * f[i].height / f[0].height, dir)
    private val year by lazy { img(R.drawable.year) }
    private val sprites by lazy { Kind.values().map { img(it.res) } }

    private var x = 60f
    private var y = GROUND
    private var vy = 0f
    private var face = 1f
    private var jumps = 0
    private var hp = 5
    private var score = 0
    private var coinCount = 0
    private var attack = 0f
    private var safe = 0f
    private var shake = 0f
    private var time = 0f
    private var left = false
    private var right = false

    fun resume() { last = 0L; sound.resume(); invalidate() }
    fun pause() { if (state == State.PLAY) state = State.PAUSE; left = false; right = false; sound.pause() }

    private fun load() {
        ground.clear(); spikes.clear(); enemies.clear(); coins.clear(); stars.clear(); fx.clear(); plats.clear(); saws.clear(); springs.clear(); hearts.clear(); bullets.clear(); bolts.clear(); reload = 0f; buffer = 0f
        val r = Random(level * 77)
        var gx = 0f
        val count = 6 + min(level, 12)
        val kinds = Kind.values().take(min(level, 11))
        check = 0f
        for (i in 0 until count) {
            val len = if (i == 0) 420f else 290f + r.nextInt(190)
            ground.add(gx to gx + len)
            if (i == count / 2) check = gx + 50
            var gap = 60f + min(level, 8) * 8
            if (i > 0) {
                // الأنواع الأحدث تظهر أكثر
                fun pick() = kinds[max(r.nextInt(kinds.size), r.nextInt(kinds.size))]
                if (r.nextInt(8) < 4 + level / 3) enemies.add(Enemy(gx + len - 60, gx + 150, gx + len - 30, pick()))
                if (level >= 9 && len > 400) enemies.add(Enemy(gx + 200, gx + 130, gx + len - 60, pick()))
                when (r.nextInt(if (level >= 4) 4 else 2)) {
                    0 -> spikes.add(gx + 90)
                    1 -> { plats.add(Plat(gx + 90, GROUND - 82, 100f, 0f)); for (k in 0..2) coins.add(PointF(gx + 110 + k * 30, GROUND - 112)) }
                    2 -> saws.add(gx + len * .5f)
                    else -> { springs.add(gx + 80); plats.add(Plat(gx + 140, GROUND - 165, 100f, 0f)); for (k in 0..2) coins.add(PointF(gx + 160 + k * 30, GROUND - 195)) }
                }
                if (level >= 16 && i % 3 == 1) bolts.add(Bolt(gx + len * .65f, i * .9f))
                for (k in 0..2) coins.add(PointF(gx + 120 + k * 30, GROUND - 40))
                if (i == count * 2 / 3) hearts.add(PointF(gx + 60, GROUND - 130))
            }
            // فجوة واسعة بمنصة متحركة
            if (level >= 3 && i % 4 == 2) { gap = 230f; plats.add(Plat(gx + len + 70, GROUND - 15, 80f, 55f)) }
            gx += len + gap
        }
        val start = gx
        ground.add(start to start + 600)
        val boss = when (level) { 5 -> Kind.LION; 10 -> Kind.BRUTE; 15, 24 -> Kind.KING; 18 -> Kind.LION; 21 -> Kind.BRUTE; else -> null }
        if (boss != null) enemies.add(Enemy(start + 420, start + 100, start + 520, boss))
        end = start + 540
        checked = false
        x = 60f; y = GROUND; vy = 0f; face = 1f; hp = 5; score = 0; coinCount = 0; attack = 0f; safe = 0f
        state = State.PLAY
        time = 0f
        prefs.edit().putInt("level", level).apply()
    }

    private fun jump() {
        val max = if (heroId == 1) 3 else 2
        // مهلة قصيرة للقفز بعد مغادرة الحافة
        if (vy > 0 && coyote <= 0 && jumps == 0) jumps = 1
        if (jumps >= max) { buffer = .12f; return }
        vy = -520f; jumps++; coyote = 0f; buffer = 0f; sound.play(sound.jump); burst(x, y, Color.WHITE, 8)
    }

    private fun shoot() {
        if (reload > 0) return
        reload = .4f; attack = max(attack, .12f)
        bullets.add(Bullet(x + face * 22, y - 30, face * 460f))
        sound.play(sound.slash)
    }

    // دورة الصاعقة: إنذار ثم ضربة
    private fun boltTime(b: Bolt) = (time + b.phase) % 3.2f

    private fun askName(then: () -> Unit) {
        val input = android.widget.EditText(context).apply { setText(playerName); hint = "اسم اللاعب"; setSingleLine(); filters = arrayOf(android.text.InputFilter.LengthFilter(14)) }
        android.app.AlertDialog.Builder(context).setTitle("اكتب اسمك").setView(input)
            .setPositiveButton("حفظ") { _, _ ->
                playerName = input.text.toString().trim().ifEmpty { "لاعب" }
                prefs.edit().putString("name", playerName).apply(); then()
            }.show()
    }

    // استئناف من نقطة الحفظ
    private fun restore() {
        x = check; checked = true; enemies.removeAll { it.x < check + 200 }
        coins.removeAll { it.x < check }
        score = prefs.getInt("cpScore", 0); coinCount = prefs.getInt("cpCoins", 0)
    }

    private fun burst(bx: Float, by: Float, color: Int, n: Int = 12) = repeat(n) {
        val a = Random.nextFloat() * 6.28f
        val v = 40 + Random.nextFloat() * 160
        fx.add(Particle(bx, by, cos(a) * v, sin(a) * v, .5f, color))
    }

    private fun hurt() {
        if (safe > 0) return
        hp--; safe = 1.2f; shake = .3f
        sound.play(sound.hit); burst(x, y - 22, Color.RED)
        if (hp <= 0) state = State.LOST
    }

    private fun update(dt: Float) {
        time += dt
        attack = max(0f, attack - dt); safe = max(0f, safe - dt); shake = max(0f, shake - dt)
        reload = max(0f, reload - dt); buffer = max(0f, buffer - dt)
        coyote = if (vy == 0f) .1f else max(0f, coyote - dt)
        val move = (if (right) 1f else 0f) - (if (left) 1f else 0f)
        if (move != 0f) face = move
        x = (x + move * (if (heroId == 2) 225f else 190f) * dt).coerceIn(14f, end + 40)
        val oldY = y
        vy += 1400 * dt
        y += vy * dt
        val seg = ground.firstOrNull { x + 10 > it.first && x - 10 < it.second }
        if (seg != null && oldY <= GROUND && y >= GROUND) { y = GROUND; vy = 0f; jumps = 0 }
        for (pl in plats) {
            val nx = pl.base + sin(time * 1.6f) * pl.range
            pl.dx = nx - pl.x
            // اللاعب يتحرك مع المنصة
            if (abs(y - pl.y) < 1 && x > pl.x - 8 && x < pl.x + pl.wide + 8) x += pl.dx
            pl.x = nx
            if (vy > 0 && oldY <= pl.y + 1 && y >= pl.y && x > pl.x - 8 && x < pl.x + pl.wide + 8) { y = pl.y; vy = 0f; jumps = 0 }
        }
        if (buffer > 0 && vy == 0f) jump()
        if (bolts.any { boltTime(it) > 2.8f && abs(x - it.x) < 18 }) hurt()
        if (vy == 0f && springs.any { abs(x - it) < 18 && y >= GROUND - 2 }) { vy = -760f; jumps = 1; sound.play(sound.jump) }
        if (saws.indices.any { abs(x - saws[it]) < 22 && sawY(it) > y - 46 && sawY(it) - 16 < y }) hurt()
        hearts.removeAll {
            val got = abs(it.x - x) < 24 && abs(it.y - (y - 24)) < 34
            if (got) { hp = min(5, hp + 2); sound.play(sound.coin); burst(it.x, it.y, Color.RED, 16) }
            got
        }
        if (!checked && x >= check && check > 0) { checked = true; sound.play(sound.coin); burst(check, GROUND - 50, Color.GREEN, 25)
            prefs.edit().putInt("cp", level).putInt("cpScore", score).putInt("cpCoins", coinCount).apply() }
        if (y > 420) {
            safe = 0f; hurt()
            val back = ground.lastOrNull { it.first < x } ?: ground[0]
            x = back.first + 30; y = GROUND - 60; vy = 0f
        }
        if (spikes.any { spikeUp(it) && abs(x - (it + 15)) < 22 && y > GROUND - 14 && y <= GROUND + 4 }) hurt()
        coins.removeAll {
            val got = abs(it.x - x) < 22 && abs(it.y - (y - 22)) < 30
            if (got) { score += 10; coinCount++; sound.play(sound.coin); burst(it.x, it.y, Color.YELLOW, 6) }
            got
        }
        for (e in enemies) updateEnemy(e, dt, oldY)
        for (b in bullets) {
            b.x += b.vx * dt; b.life -= dt
            stars.firstOrNull { abs(it.x - b.x) < 16 && abs(it.y - b.y) < 16 }?.let { it.life = 0f; b.life = 0f; score += 20 }
            val e = enemies.firstOrNull { it.hp > 0 && abs(it.x - b.x) < it.kind.h * .35f && b.y > it.y - it.kind.h && b.y < it.y } ?: continue
            if (b.life <= 0) continue
            b.life = 0f
            // المعلّم يصد الطلقات من الأمام
            if (e.kind.ai == AI.GUARD && (b.x - e.x) * e.dir > 0) { e.swing = .4f; burst(b.x, b.y, Color.YELLOW, 8) }
            else if (e.flash <= 0) damage(e)
        }
        bullets.removeAll { it.life <= 0 }
        stars.forEach {
            it.x += it.vx * dt; it.life -= dt
            if (abs(it.x - x) < 16 && it.y > y - 50 && it.y < y) { it.life = 0f; hurt() }
            // السيف يصد نجوم النينجا
            if (attack > 0 && (it.x - x) * face > 0 && abs(it.x - x) < 55 && abs(it.y - (y - 24)) < 36) {
                it.life = 0f; score += 20; burst(it.x, it.y, Color.WHITE, 6)
            }
        }
        stars.removeAll { it.life <= 0 }
        enemies.removeAll { it.hp <= 0 }
        fx.forEach { it.x += it.vx * dt; it.y += it.vy * dt; it.vy += 300 * dt; it.life -= dt }
        fx.removeAll { it.life <= 0 }
        if (state == State.PLAY && x >= end && enemies.none { it.kind.ai == AI.BOSS }) {
            state = State.WON; sound.play(sound.win)
            unlocked = max(unlocked, min(LEVELS, level + 1))
            prefs.edit().putInt("unlocked", unlocked).putInt("total", prefs.getInt("total", 0) + score)
                .putInt("best$level", max(score, prefs.getInt("best$level", 0))).remove("cp").apply()
        }
    }

    private fun spikeUp(at: Float) = level < 7 || sin(time * 2.6f + at) > -.2f
    private fun sawY(i: Int) = GROUND - 18 - abs(sin(time * (1.5f + level * .07f) + i * 1.7f)) * 100

    private fun damage(e: Enemy) {
        e.hp--; e.flash = .4f; shake = .15f
        if (e.kind.ai != AI.BOSS) e.x = (e.x + face * 14).coerceIn(e.min, e.max)
        sound.play(sound.hit); burst(e.x, e.y - e.kind.h / 2, Color.WHITE)
        if (e.hp <= 0) { score += e.kind.points; burst(e.x, e.y - 20, 0xFFFFC928.toInt(), 30) }
    }

    private fun updateEnemy(e: Enemy, dt: Float, oldY: Float) {
        e.flash = max(0f, e.flash - dt); e.timer -= dt
        e.swing = max(0f, e.swing - dt)
        val dx = e.x - x
        var speed = e.kind.speed + level * 4
        when (e.kind.ai) {
            AI.WALK -> if (abs(dx) < 160 && x > e.min && x < e.max) { speed *= 1.6f; e.dir = if (dx > 0) -1f else 1f }
            AI.GUARD -> if (abs(dx) < 140) e.dir = if (dx > 0) -1f else 1f
            AI.HOP -> if (e.timer <= 0 && e.y >= GROUND) { e.vy = if (e.kind == Kind.RABBIT) -560f else -430f; e.timer = 1.6f }
            AI.SHOOT -> if (abs(dx) < 340) {
                speed = 0f; e.dir = if (dx > 0) -1f else 1f
                if (e.timer <= 0) {
                    stars.add(Star(e.x, GROUND - 24, e.dir * (190 + level * 6)))
                    e.timer = max(1.2f, 2.6f - level * .08f); e.swing = .35f; sound.play(sound.slash)
                }
            }
            AI.CHARGE, AI.BOSS -> {
                // ينذر ثم يهجم ثم يتعب
                val boss = e.kind.ai == AI.BOSS
                if (e.tired > 0) { e.tired -= dt; speed = 0f }
                else if (e.charge > 0) {
                    e.charge -= dt; speed = if (boss) 280f else 230f
                    if (e.charge <= 0) { e.tired = if (boss) 1.4f else .9f; e.timer = if (boss) 3f else 2.6f }
                } else if (e.timer <= .7f && abs(dx) < 420) {
                    speed = 0f; e.dir = if (dx > 0) -1f else 1f
                    if (e.timer <= 0) {
                        e.charge = .9f
                        // الزعماء الأقوياء يقفزون ويرمون
                        if (e.kind == Kind.BRUTE || e.kind == Kind.KING) e.vy = -420f
                        if (e.kind == Kind.KING) stars.add(Star(e.x, GROUND - 24, e.dir * 300))
                    }
                }
            }
        }
        e.moving = speed > 0
        if (abs(dx) < 55 && e.hp > 0) e.swing = max(e.swing, .1f)
        e.x += e.dir * speed * dt
        if (e.x < e.min) { e.x = e.min; e.dir = 1f }
        if (e.x > e.max) { e.x = e.max; e.dir = -1f }
        e.vy += 1400 * dt; e.y += e.vy * dt
        if (e.y >= GROUND) { e.y = GROUND; e.vy = 0f }
        if (e.hp <= 0 || e.flash > 0) return
        val h = e.kind.h
        val near = abs(e.x - x)
        val top = e.y - h
        if (near < h * .3f + 10 && vy > 0 && oldY <= top + 14 && y >= top) {
            // القفز على رأس العدو
            vy = -430f; jumps = 1; damage(e)
        } else if (attack > 0 && (e.x - x) * face > -10 && near < 40 + h * .3f && y > top && y - 50 < e.y) {
            // المعلّم يصد السيف: اقفز على رأسه
            if (e.kind.ai == AI.GUARD) { e.flash = .4f; e.swing = .4f; burst(e.x - face * 15, y - 30, Color.YELLOW, 8) } else damage(e)
        }
        else if (near < h * .3f + 8 && y > top + 8 && y - 44 < e.y && e.tired <= 0) hurt()
    }

    private fun sprite(c: Canvas, b: Bitmap, cx: Float, foot: Float, h: Float, dir: Float, squash: Float = 1f) {
        val half = h * b.width / b.height / 2
        c.save(); c.translate(cx, foot); c.scale(dir, squash)
        c.drawBitmap(b, null, RectF(-half, -h, half, 0f), p)
        c.restore()
    }

    private fun circle(c: Canvas, cx: Float, cy: Float, r: Float, color: Int) { p.color = color; c.drawCircle(cx, cy, r, p) }
    private fun box(c: Canvas, l: Float, t: Float, r: Float, b: Float, color: Int, round: Float = 0f) {
        p.color = color; c.drawRoundRect(l, t, r, b, round, round, p)
    }
    private fun text(c: Canvas, t: String, tx: Float, ty: Float, size: Float, color: Int = Color.WHITE) {
        p.color = color; p.textSize = size; p.textAlign = Paint.Align.CENTER; p.isFakeBoldText = true
        c.drawText(t, tx, ty, p)
    }
    private fun tri(c: Canvas, ax: Float, ay: Float, bx: Float, by: Float, cx: Float, cy: Float, color: Int) {
        p.color = color
        c.drawPath(Path().apply { moveTo(ax, ay); lineTo(bx, by); lineTo(cx, cy); close() }, p)
    }

    private fun ninja(c: Canvas) {
        if (safe > 0 && (time * 14).toInt() % 2 == 0) return
        val running = (left || right) && vy == 0f
        p.color = Color.BLACK; p.alpha = 60; c.drawOval(x - 18, GROUND - 4, x + 18, GROUND + 4, p); p.alpha = 255
        val i = when {
            state == State.WON -> 9
            state == State.LOST || safe > .85f -> 8
            attack > 0 -> 6
            vy < 0 -> 4
            vy > 40 -> 5
            running -> 1 + (time * 10).toInt() % 3
            else -> 0
        }
        pose(c, heroes[heroId], i, x, y, 58f, face)
        if (attack > 0) {
            p.color = Color.WHITE; p.style = Paint.Style.STROKE; p.strokeWidth = 6f
            val start = if (face > 0) -80f else 260f
            c.drawArc(x - 48, y - 74, x + 48, y + 22, start, face * 150f * (1 - attack / .25f), false, p)
            p.style = Paint.Style.FILL
        }
    }

    private fun world(c: Canvas) {
        val cam = (x - w * .35f).coerceIn(0f, max(0f, end + 60 - w))
        // لوحة المرحلة مكررة بانعكاس مع حركة بطيئة
        val bg = if (level > 15) level - 10 else if (level <= 5) level - 1 else intArrayOf(5, 0, 1, 5, 4, 2, 5, 3, 5, 4)[level - 6]
        val tint = if (level <= 5 || level > 15) 0xFFFFFFFF else longArrayOf(0xFFFFFFFF, 0xFF7C86C8, 0xFFFFB38A, 0xFFFFA070, 0xFFD97070, 0xFF6F7FC0, 0xFF667AB8, 0xFFC39BE8, 0xFFA98ADF, 0xFF8A6FA8)[(level - 6).coerceAtMost(9)]
        p.alpha = 255
        p.colorFilter = PorterDuffColorFilter(tint.toInt(), PorterDuff.Mode.MULTIPLY)
        val art = backs[bg]
        val bw = 360f * art.width / art.height
        val off = cam * .25f
        var i = (off / bw).toInt()
        while (i * bw - off < w) {
            val bx = i * bw - off
            c.save()
            if (i % 2 != 0) c.scale(-1f, 1f, bx + bw / 2, 0f)
            c.drawBitmap(art, null, RectF(bx, 0f, bx + bw + 1, 360f), p)
            c.restore()
            i++
        }
        p.colorFilter = null
        c.save()
        val jitter = if (shake > 0) Random.nextFloat()*5-2.5f else 0f
        c.translate(-cam+jitter,jitter)
        val edge = intArrayOf(0xFFD6A12E.toInt(), 0xFF2F8F83.toInt(), 0xFFD62828.toInt(), 0xFFE88BA0.toInt(), 0xFFD9AE4C.toInt(), 0xFFB8692A.toInt(),
            0xFF1FAF5A.toInt(), 0xFF14B8A6.toInt(), 0xFF22A7C0.toInt(), 0xFF3FA34D.toInt(), 0xFF2E9E4F.toInt(), 0xFF1F9D63.toInt(), 0xFF35B56A.toInt(), 0xFF2C8F5B.toInt(), 0xFF3A8FD0.toInt())[bg]
        ground.forEach {
            box(c, it.first, GROUND + 5, it.second, 380f, 0x44000000, 14f)
            box(c, it.first, GROUND - 3, it.second, 380f, edge, 14f)
            box(c, it.first + 3, GROUND + 5, it.second - 3, 380f, 0xFFF4EFE6.toInt(), 12f)
            box(c, it.first + 14, GROUND + 26, it.second - 14, 380f, 0xFFE3DACB.toInt(), 22f)
            box(c, it.first + 30, GROUND + 52, it.second - 30, 380f, 0xFFD0C5B4.toInt(), 30f)
        }
        plats.forEach {
            box(c, it.x, it.y, it.x + it.wide, it.y + 16, edge, 8f)
            box(c, it.x + 3, it.y + 5, it.x + it.wide - 3, it.y + 14, 0xFFF4EFE6.toInt(), 6f)
        }
        springs.forEach {
            box(c, it - 16, GROUND - 9, it + 16, GROUND - 3, 0xFFFF4D6D.toInt(), 3f)
            box(c, it - 10, GROUND - 5, it + 10, GROUND, 0xFF3A3340.toInt())
        }
        saws.forEachIndexed { i, sx ->
            val sy = sawY(i)
            c.save(); c.rotate(time * 500, sx, sy)
            for (k in 0..7) { c.rotate(45f, sx, sy); tri(c, sx - 5, sy - 13, sx + 7, sy - 22, sx + 5, sy - 13, 0xFF596273.toInt()) }
            circle(c, sx, sy, 15f, 0xFFB9C2CF.toInt()); circle(c, sx, sy, 4f, 0xFF3A3340.toInt()); c.restore()
        }
        hearts.forEach { text(c, "♥", it.x, it.y + sin(time * 4) * 4, 34f, 0xFFFF334D.toInt()) }
        if (check > 0) { box(c, check, GROUND - 70, check + 4, GROUND, Color.WHITE); box(c, check + 4, GROUND - 70, check + 34, GROUND - 50, if (checked) Color.GREEN else Color.GRAY) }
        // hazards and shimmering coins
        spikes.forEach { if (spikeUp(it)) for(k in 0..2) { tri(c,it+k*10,GROUND,it+k*10+5,GROUND-17,it+k*10+10,GROUND,0xFF3A3340.toInt()); tri(c,it+k*10+3,GROUND-3,it+k*10+5,GROUND-14,it+k*10+7,GROUND-3,Color.WHITE) } }
        coins.forEach {
            val cy=it.y+sin(time*4+it.x)*4
            circle(c,it.x,cy,10f,0x55FFF36A); circle(c,it.x,cy,7f,0xFFFFC928.toInt())
            p.color=0xFFFFF2A0.toInt(); p.style=Paint.Style.STROKE; p.strokeWidth=2f; c.drawCircle(it.x,cy,5f,p); p.style=Paint.Style.FILL
        }
        for (e in enemies) {
            val k = e.kind
            if (e.flash > 0 && (time * 20).toInt() % 2 == 0) continue
            p.color = Color.BLACK; p.alpha = 60; c.drawOval(e.x - k.h * .3f, GROUND - 4, e.x + k.h * .3f, GROUND + 4, p); p.alpha = 255
            val shiver = if ((k.ai == AI.BOSS || k.ai == AI.CHARGE) && e.charge <= 0 && e.tired <= 0 && e.timer <= .7f) sin(time * 60) * 3 else 0f
            val squash = if (e.tired > 0) .86f else 1f + sin(time * 8 + e.min) * .04f
            val f = anims[k.res]
            val dir = if (e.dir > 0) 1f else -1f
            if (f == null) sprite(c, sprites[k.ordinal], e.x + shiver, e.y, k.h, dir, squash)
            else {
                val i = when {
                    e.flash > 0 && e.swing <= 0 -> 8
                    e.charge > 0 -> 7
                    e.y < GROUND -> if (e.vy < 0) 4 else 5
                    e.swing > 0 -> 6
                    e.tired > 0 -> 0
                    e.moving -> 1 + (time * 9 + e.min).toInt() % 3
                    else -> 0
                }
                pose(c, f, i, e.x + shiver, e.y, k.h, dir)
            }
            if (shiver != 0f) text(c, "!", e.x, e.y - k.h - 6, 30f, Color.RED)
            if (k.ai == AI.BOSS) {
                box(c, e.x - 38, e.y - k.h - 4, e.x + 38, e.y - k.h + 3, 0xFF2A1729.toInt(), 4f)
                box(c, e.x - 36, e.y - k.h - 2, e.x - 36 + 72f * e.hp / k.hp, e.y - k.h + 1, Color.RED, 3f)
            }
        }
        stars.forEach {
            c.save(); c.rotate(time * 900, it.x, it.y)
            box(c, it.x - 10, it.y - 2.5f, it.x + 10, it.y + 2.5f, 0xFF232946.toInt(), 2f)
            box(c, it.x - 2.5f, it.y - 10, it.x + 2.5f, it.y + 10, 0xFF232946.toInt(), 2f)
            circle(c, it.x, it.y, 2.5f, Color.WHITE); c.restore()
        }
        bolts.forEach {
            val k = boltTime(it)
            box(c, it.x - 20, GROUND - 4, it.x + 20, GROUND, 0xFFFFE14D.toInt(), 3f)
            if (k > 2.1f && k <= 2.8f) text(c, "⚠", it.x, GROUND - 90, 28f, Color.YELLOW)
            if (k > 2.8f) for (j in 0..6) { p.color = Color.WHITE; p.strokeWidth = 5f
                c.drawLine(it.x + (if (j % 2 == 0) -10 else 10), j * GROUND / 7, it.x + (if (j % 2 == 0) 10 else -10), (j + 1) * GROUND / 7, p) }
        }
        bullets.forEach { circle(c, it.x, it.y, 9f, 0x66FF7A00); circle(c, it.x, it.y, 5f, 0xFFFFE14D.toInt()) }
        // finish marker
        box(c,end,GROUND-94,end+5,GROUND,0xFFFFE6B0.toInt()); tri(c,end+5,GROUND-92,end+48,GROUND-77,end+5,GROUND-62,0xFFE84D54.toInt())
        ninja(c)
        fx.forEach { circle(c,it.x,it.y,2+it.life*5,it.color) }
        c.restore()
    }

    // ثلاثة صفوف متعرجة
    private fun node(n: Int): PointF {
        val row = (n - 1) / 8
        val col = if (row == 1) 7 - (n - 1) % 8 else (n - 1) % 8
        return PointF(w * (.08f + col * .12f), 82f + row * 78f)
    }

    private fun need(i: Int) = if (i < 3) i * 4 else 0

    // مراكز الأزرار: يسار، يمين، هجوم، قفز
    private fun buttons() = listOf(PointF(58f, 315f), PointF(145f, 315f), PointF(w - 145, 315f), PointF(w - 58, 315f), PointF(w - 100, 232f))

    override fun onDraw(c: Canvas) {
        val now = System.nanoTime()
        val dt = if (last == 0L) 0f else min((now - last) / 1e9f, .033f)
        last = now
        s = height / 360f; w = width / s
        c.scale(s, s)
        if (state == State.PLAY) update(dt)
        p.alpha = 255
        if (state == State.MENU || state == State.MAP || state == State.SETTINGS) {
            c.drawBitmap(backs[5], null, RectF(0f, 0f, w, max(360f, w / 1.29f)), p)
            c.drawColor(0x77000000)
            if (state == State.SETTINGS) {
                box(c, w / 2 - 200, 70f, w / 2 + 200, 300f, 0xDD232946.toInt(), 24f)
                text(c, "الإعدادات", w / 2, 115f, 30f, 0xFFFFC928.toInt())
                text(c, "المطور", w / 2, 160f, 18f, Color.LTGRAY)
                text(c, "khader abo salha", w / 2, 190f, 26f)
                text(c, "Gmail: mankhader@gmail.com", w / 2, 228f, 20f)
                text(c, "اللاعب: $playerName  (المس هنا للتغيير)", w / 2, 255f, 17f, 0xFFFFC928.toInt())
                text(c, "المس للرجوع", w / 2, 285f, 17f, Color.LTGRAY)
            } else if (state == State.MENU) {
                pose(c, heroes[heroId], 9, w * .2f, 310f, 190f, 1f)
                sprite(c, year, w * .86f, 320f, 250f, 1f)
                text(c, "قفزة النينجا", w / 2, 150f, 52f, 0xFFFFC928.toInt())
                text(c, "المس للبدء", w / 2, 230f, 24f)
                if (playerName.isNotEmpty()) text(c, "أهلاً $playerName", w / 2, 190f, 22f)
            } else {
                text(c, "خريطة المراحل", w / 2, 36f, 26f)
                text(c, "$playerName | ${prefs.getInt("total", 0)}", w - 90, 32f, 17f, 0xFFFFC928.toInt())
                p.color = 0xFFFFE6B0.toInt(); p.strokeWidth = 5f
                for (n in 1 until LEVELS) { val a = node(n); val b = node(n + 1); c.drawLine(a.x, a.y, b.x, b.y, p) }
                for (n in 1..LEVELS) {
                    val a = node(n)
                    circle(c, a.x, a.y, if (n % 5 == 0) 27f else 22f, if (n > unlocked) Color.GRAY else if (n % 5 == 0) 0xFFD62828.toInt() else 0xFF2F8F83.toInt())
                    text(c, "$n", a.x, a.y + 7, 20f)
                }
                for (i in 0..5) {
                    val hx = w / 2 + (i - 2.5f) * 90
                    circle(c, hx, 316f, 34f, if (i == heroId) 0xFFFFC928.toInt() else 0x88FFFFFF.toInt())
                    p.alpha = 255; pose(c, heroes[i], 0, hx, 346f, 62f, 1f)
                    if (unlocked < need(i)) text(c, "م ${need(i)}", hx, 322f, 18f, Color.RED)
                }
            }
            if (state != State.SETTINGS) {
                circle(c, 32f, 32f, 22f, 0xCC232946.toInt())
                text(c, "⚙", 32f, 42f, 28f)
            }
        } else {
            world(c)
            // premium glass HUD
            box(c, 12f, 9f, 132f, 43f, 0x88301D2B.toInt(), 18f)
            for (i in 0 until 5) text(c, "♥", 27f+i*21f, 36f, 22f, if(i<hp) 0xFFFF334D.toInt() else 0xFF74545C.toInt())
            box(c, w/2-88, 7f, w/2+88, 45f, 0xAA301D2B.toInt(), 18f)
            text(c, "المرحلة $level  |  $score", w/2, 34f, 19f)
            circle(c,w-118,27f,17f,0xFFFFC52E.toInt()); text(c,"◆",w-118,33f,16f,0xFFFFF4B8.toInt()); text(c,"$coinCount",w-88,34f,18f)
            circle(c,w-28,27f,20f,0xAA172435.toInt()); text(c,"Ⅱ",w-28,36f,23f)
            buttons().forEachIndexed { i, b ->
                circle(c,b.x,b.y,38f,0x99202D43.toInt()); p.color=0xFF62DDF4.toInt(); p.style=Paint.Style.STROKE; p.strokeWidth=2.5f; c.drawCircle(b.x,b.y,38f,p); p.style=Paint.Style.FILL
                text(c,listOf("◀","▶","⚔","▲","🔥")[i],b.x,b.y+10,27f)
            }
            if (state != State.PLAY) {
                c.drawColor(0xAA000000.toInt())
                val msg = when (state) { State.WON -> "فزت!"; State.LOST -> "حاول مجدداً"; else -> "إيقاف مؤقت" }
                text(c, msg, w / 2, 170f, 44f)
                text(c, "المس للمتابعة", w / 2, 220f, 20f)
                if (state != State.WON) text(c, "الخريطة", w / 2, 290f, 24f, 0xFFFFC928.toInt())
            }
        }
        postInvalidateOnAnimation()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val a = e.actionMasked
        val down = a == MotionEvent.ACTION_DOWN || a == MotionEvent.ACTION_POINTER_DOWN
        if (state != State.PLAY) {
            if (a == MotionEvent.ACTION_DOWN) {
                val tx = e.x / s; val ty = e.y / s
                when {
                    state == State.SETTINGS -> if (ty in 236f..265f) askName {} else state = State.MENU
                    (state == State.MENU || state == State.MAP) && hypot(tx - 32f, ty - 32f) < 34 -> state = State.SETTINGS
                    state == State.MENU && playerName.isEmpty() -> askName { state = State.MAP }
                    state == State.MENU || state == State.WON -> state = State.MAP
                    state == State.MAP -> {
                        for (i in 0..5) if (hypot(tx - (w / 2 + (i - 2.5f) * 90), ty - 316f) < 40 && unlocked >= need(i)) {
                            heroId = i; prefs.edit().putInt("hero", i).apply()
                        }
                        for (n in 1..unlocked) if (hypot(tx - node(n).x, ty - node(n).y) < 30) { level = n; val cp = prefs.getInt("cp", 0) == n; load(); if (cp) restore() }
                    }
                    ty > 260 -> state = State.MAP
                    state == State.PAUSE -> state = State.PLAY
                    else -> {
                        // إعادة المحاولة من نقطة الحفظ
                        val saved = checked
                        load()
                        if (saved) restore()
                    }
                }
            }
            return true
        }
        val b = buttons()
        fun on(i: Int, k: Int) = hypot(e.getX(i) / s - b[k].x, e.getY(i) / s - b[k].y) < 48
        left = false; right = false
        val up = a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_POINTER_UP || a == MotionEvent.ACTION_CANCEL
        for (i in 0 until e.pointerCount) {
            if (up && i == e.actionIndex) continue
            if (on(i, 0)) left = true
            if (on(i, 1)) right = true
        }
        if (down) {
            val i = e.actionIndex
            if (on(i, 2) && attack == 0f) { attack = .25f; sound.play(sound.slash) }
            if (on(i, 3)) jump()
            if (on(i, 4)) shoot()
            if (e.getX(i) / s > w - 60 && e.getY(i) / s < 60) { state = State.PAUSE; left = false; right = false }
        }
        return true
    }
}
