package com.gopinath.onefinger.core.engine

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class Vec(val x: Float, val y: Float)

data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width get() = right - left
    val height get() = bottom - top
    val centerX get() = (left + right) / 2f
    val centerY get() = (top + bottom) / 2f
    fun contains(x: Float, y: Float) = x in left..right && y in top..bottom
    fun offset(dx: Float, dy: Float) = Box(left + dx, top + dy, right + dx, bottom + dy)
    fun intersects(o: Box) = left < o.right && right > o.left && top < o.bottom && bottom > o.top
}

object Geometry {
    fun dist2(ax: Float, ay: Float, bx: Float, by: Float): Float {
        val dx = ax - bx
        val dy = ay - by
        return dx * dx + dy * dy
    }

    fun pointInCircle(px: Float, py: Float, cx: Float, cy: Float, r: Float) = dist2(px, py, cx, cy) <= r * r

    fun circlesOverlap(ax: Float, ay: Float, ar: Float, bx: Float, by: Float, br: Float): Boolean {
        val r = ar + br
        return dist2(ax, ay, bx, by) < r * r
    }

    /** Circle vs axis-aligned box: closest-point test. */
    fun circleIntersectsBox(cx: Float, cy: Float, r: Float, b: Box): Boolean {
        val nx = cx.coerceIn(b.left, b.right)
        val ny = cy.coerceIn(b.top, b.bottom)
        return dist2(cx, cy, nx, ny) < r * r
    }

    /** Horizontal overlap of two spans [aL,aR] and [bL,bR]; null when they don't overlap. */
    fun overlap(aL: Float, aR: Float, bL: Float, bR: Float): Pair<Float, Float>? {
        val l = max(aL, bL)
        val r = min(aR, bR)
        return if (r > l) l to r else null
    }

    fun approx(a: Float, b: Float, eps: Float) = abs(a - b) <= eps
}
