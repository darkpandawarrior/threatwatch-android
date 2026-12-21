package io.github.darkpandawarrior.threatwatch.core.designsystem.sketch

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate

/** What the figure's face is doing. */
enum class Expression { Neutral, Alert, Happy, Sleepy, Worried }

/** Headgear that tells the characters apart at a glance. */
enum class Hat { None, Cap, Fedora, Hardhat }

/**
 * Draws a pencil stick figure: wobbly limbs, a scribbled round head, tiny eyes that blink, and an
 * optional hat. [x] is the figure's centre, [groundY] the ground line, [h] its standing height in
 * canvas units. Joints are solved into [joints] so a scene can attach props to the hands.
 * The far-side limbs are drawn lighter to give a little depth.
 */
fun DrawScope.drawStickFigure(
    pen: RoughPen,
    pose: Pose,
    joints: FigureJoints,
    x: Float,
    groundY: Float,
    h: Float,
    faceRight: Boolean = true,
    expression: Expression = Expression.Neutral,
    hat: Hat = Hat.None,
    blink: Boolean = false,
    color: Color = pen.color,
) {
    Skeleton.solve(pose, x, groundY, h, faceRight, joints)
    val p = joints.p
    val s = if (faceRight) 1f else -1f
    val far = color.copy(alpha = color.alpha * 0.62f)
    val hip = Offset(p[FigureJoints.HIP], p[FigureJoints.HIP + 1])
    val neck = Offset(p[FigureJoints.NECK], p[FigureJoints.NECK + 1])
    val head = Offset(p[FigureJoints.HEAD], p[FigureJoints.HEAD + 1])
    val shoulder = Offset(hip.x + (neck.x - hip.x) * 0.9f, hip.y + (neck.y - hip.y) * 0.9f)
    val r = joints.headRadius
    val toe = 0.07f * h * s

    // Far limbs first.
    roughLine(pen, shoulder, Offset(p[FigureJoints.B_ELBOW], p[FigureJoints.B_ELBOW + 1]), far)
    roughLine(pen, Offset(p[FigureJoints.B_ELBOW], p[FigureJoints.B_ELBOW + 1]), Offset(p[FigureJoints.B_HAND], p[FigureJoints.B_HAND + 1]), far)
    roughLine(pen, hip, Offset(p[FigureJoints.B_KNEE], p[FigureJoints.B_KNEE + 1]), far)
    roughLine(pen, Offset(p[FigureJoints.B_KNEE], p[FigureJoints.B_KNEE + 1]), Offset(p[FigureJoints.B_FOOT], p[FigureJoints.B_FOOT + 1]), far)
    roughLine(pen, Offset(p[FigureJoints.B_FOOT], p[FigureJoints.B_FOOT + 1]), Offset(p[FigureJoints.B_FOOT] + toe, p[FigureJoints.B_FOOT + 1]), far)

    // Spine and neck.
    roughLine(pen, hip, neck, color)
    val nx = head.x - neck.x
    val ny = head.y - neck.y
    val nl = kotlin.math.sqrt(nx * nx + ny * ny).coerceAtLeast(0.001f)
    roughLine(pen, neck, Offset(head.x - nx / nl * r, head.y - ny / nl * r), color)

    // Near limbs.
    roughLine(pen, hip, Offset(p[FigureJoints.F_KNEE], p[FigureJoints.F_KNEE + 1]), color)
    roughLine(pen, Offset(p[FigureJoints.F_KNEE], p[FigureJoints.F_KNEE + 1]), Offset(p[FigureJoints.F_FOOT], p[FigureJoints.F_FOOT + 1]), color)
    roughLine(pen, Offset(p[FigureJoints.F_FOOT], p[FigureJoints.F_FOOT + 1]), Offset(p[FigureJoints.F_FOOT] + toe, p[FigureJoints.F_FOOT + 1]), color)
    roughLine(pen, shoulder, Offset(p[FigureJoints.F_ELBOW], p[FigureJoints.F_ELBOW + 1]), color)
    roughLine(pen, Offset(p[FigureJoints.F_ELBOW], p[FigureJoints.F_ELBOW + 1]), Offset(p[FigureJoints.F_HAND], p[FigureJoints.F_HAND + 1]), color)

    // Head, face and hat share the head's tilt.
    roughCircle(pen, head, r, color)
    rotate(s * (pose.lean + pose.head), head) {
        drawFace(pen, head, r, s, expression, blink, color)
        drawHat(pen, head, r, s, hat, color)
    }
}

private fun DrawScope.drawFace(
    pen: RoughPen,
    head: Offset,
    r: Float,
    s: Float,
    expression: Expression,
    blink: Boolean,
    color: Color,
) {
    val w = (pen.strokeWidth * 0.8f)
    val eyeY = head.y - 0.12f * r
    val e1 = Offset(head.x + s * 0.18f * r, eyeY)
    val e2 = Offset(head.x + s * 0.62f * r, eyeY)
    val closed = blink || expression == Expression.Sleepy
    when {
        closed -> {
            drawLine(color, Offset(e1.x - 0.12f * r, e1.y), Offset(e1.x + 0.12f * r, e1.y), w, StrokeCap.Round)
            drawLine(color, Offset(e2.x - 0.12f * r, e2.y), Offset(e2.x + 0.12f * r, e2.y), w, StrokeCap.Round)
        }
        expression == Expression.Happy -> {
            happyEye(e1, r, w, color)
            happyEye(e2, r, w, color)
        }
        else -> {
            val dot = if (expression == Expression.Alert) 0.17f * r else 0.11f * r
            drawCircle(color, maxOf(dot, pen.strokeWidth * 0.5f), e1)
            drawCircle(color, maxOf(dot, pen.strokeWidth * 0.5f), e2)
        }
    }
    val mouth = Offset(head.x + s * 0.4f * r, head.y + 0.5f * r)
    when (expression) {
        Expression.Neutral -> drawLine(color, Offset(mouth.x - 0.2f * r, mouth.y), Offset(mouth.x + 0.2f * r, mouth.y), w, StrokeCap.Round)
        Expression.Alert -> drawCircle(color, 0.13f * r, mouth, style = pen.stroke(w * 0.8f))
        Expression.Sleepy -> drawLine(color, Offset(mouth.x - 0.1f * r, mouth.y), Offset(mouth.x + 0.12f * r, mouth.y + 0.02f * r), w, StrokeCap.Round)
        Expression.Happy -> {
            drawLine(color, Offset(mouth.x - 0.25f * r, mouth.y - 0.04f * r), Offset(mouth.x, mouth.y + 0.14f * r), w, StrokeCap.Round)
            drawLine(color, Offset(mouth.x, mouth.y + 0.14f * r), Offset(mouth.x + 0.25f * r, mouth.y - 0.04f * r), w, StrokeCap.Round)
        }
        Expression.Worried -> {
            drawLine(color, Offset(mouth.x - 0.25f * r, mouth.y + 0.06f * r), Offset(mouth.x, mouth.y - 0.08f * r), w, StrokeCap.Round)
            drawLine(color, Offset(mouth.x, mouth.y - 0.08f * r), Offset(mouth.x + 0.25f * r, mouth.y + 0.06f * r), w, StrokeCap.Round)
        }
    }
    if (expression == Expression.Worried || expression == Expression.Alert) {
        val slant = if (expression == Expression.Worried) 0.2f * r else -0.06f * r
        drawLine(color, Offset(e1.x - 0.2f * r, eyeY - 0.3f * r + slant), Offset(e1.x + 0.15f * r, eyeY - 0.3f * r - slant), w, StrokeCap.Round)
        drawLine(color, Offset(e2.x - 0.15f * r, eyeY - 0.3f * r - slant), Offset(e2.x + 0.2f * r, eyeY - 0.3f * r + slant), w, StrokeCap.Round)
    }
}

private fun DrawScope.happyEye(
    e: Offset,
    r: Float,
    w: Float,
    color: Color,
) {
    drawLine(color, Offset(e.x - 0.12f * r, e.y + 0.06f * r), Offset(e.x, e.y - 0.08f * r), w, StrokeCap.Round)
    drawLine(color, Offset(e.x, e.y - 0.08f * r), Offset(e.x + 0.12f * r, e.y + 0.06f * r), w, StrokeCap.Round)
}

private fun DrawScope.drawHat(
    pen: RoughPen,
    head: Offset,
    r: Float,
    s: Float,
    hat: Hat,
    color: Color,
) {
    fun at(
        lx: Float,
        ly: Float,
    ) = Offset(head.x + s * lx * r, head.y + ly * r)
    when (hat) {
        Hat.None -> Unit
        Hat.Cap -> {
            roughLine(pen, at(-0.95f, -0.45f), at(-0.7f, -1.2f), color)
            roughLine(pen, at(-0.7f, -1.2f), at(0.7f, -1.2f), color)
            roughLine(pen, at(0.7f, -1.2f), at(0.95f, -0.45f), color)
            roughLine(pen, at(0.4f, -0.55f), at(1.9f, -0.45f), color)
            roughLine(pen, at(-0.95f, -0.45f), at(0.95f, -0.45f), color)
        }
        Hat.Fedora -> {
            roughLine(pen, at(-1.7f, -0.62f), at(1.7f, -0.62f), color)
            roughLine(pen, at(-0.85f, -0.62f), at(-0.7f, -1.5f), color)
            roughLine(pen, at(-0.7f, -1.5f), at(0.7f, -1.5f), color)
            roughLine(pen, at(0.7f, -1.5f), at(0.85f, -0.62f), color)
            roughLine(pen, at(-0.82f, -0.85f), at(0.82f, -0.85f), color)
        }
        Hat.Hardhat -> {
            roughLine(pen, at(-1.0f, -0.4f), at(-0.8f, -1.15f), color)
            roughLine(pen, at(-0.8f, -1.15f), at(0.8f, -1.15f), color)
            roughLine(pen, at(0.8f, -1.15f), at(1.0f, -0.4f), color)
            roughLine(pen, at(-1.35f, -0.4f), at(1.35f, -0.4f), color)
            roughLine(pen, at(0f, -1.15f), at(0f, -0.4f), color)
        }
    }
}
