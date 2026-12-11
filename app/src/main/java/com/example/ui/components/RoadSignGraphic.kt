package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.TrafficSignType
import com.example.ui.theme.SignBlack
import com.example.ui.theme.SignGreen
import com.example.ui.theme.SignOrange
import com.example.ui.theme.SignRed
import com.example.ui.theme.SignWhite
import com.example.ui.theme.SignYellow
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun RoadSignGraphic(
  signType: TrafficSignType,
  modifier: Modifier = Modifier,
  size: Dp = 112.dp,
  showTextOnBlankShape: Boolean = false,
) {
  val textMeasurer = rememberTextMeasurer()
  Box(
    modifier =
      modifier.size(size).semantics {
        contentDescription = "Traffic sign diagram: ${signType.shapeAndColor}"
      },
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.size(size)) {
      val w = this.size.width
      val h = this.size.height
      val stroke = w * 0.045f

      when (signType) {
        TrafficSignType.STOP_OCTAGON -> drawOctagon(w, h, stroke, textMeasurer, showTextOnBlankShape)
        TrafficSignType.YIELD_TRIANGLE ->
          drawYieldTriangle(w, h, stroke, textMeasurer, showTextOnBlankShape)
        TrafficSignType.SCHOOL_PENTAGON -> drawPentagon(w, h, stroke)
        TrafficSignType.NO_PASSING_PENNANT ->
          drawPennant(w, h, stroke, textMeasurer, showTextOnBlankShape)
        TrafficSignType.RAILROAD_CIRCLE -> drawRailroadCircle(w, h, stroke, textMeasurer)
        TrafficSignType.RAILROAD_CROSSBUCK ->
          drawCrossbuck(w, h, stroke, textMeasurer, showTextOnBlankShape)
        TrafficSignType.WORK_ZONE_ORANGE -> drawDiamond(w, h, stroke, SignOrange, SignBlack)
        TrafficSignType.WARNING_CURVE -> drawCurveDiamond(w, h, stroke)
        TrafficSignType.WARNING_MERGE -> drawMergeDiamond(w, h, stroke)
        TrafficSignType.WARNING_SLIPPERY -> drawSlipperyDiamond(w, h, stroke)
        TrafficSignType.WARNING_TWO_WAY -> drawTwoWayDiamond(w, h, stroke)
        TrafficSignType.DO_NOT_ENTER ->
          drawDoNotEnter(w, h, stroke, textMeasurer, showTextOnBlankShape)
        TrafficSignType.REGULATORY_RECTANGLE -> drawRegulatoryRect(w, h, stroke, textMeasurer)
        TrafficSignType.GUIDE_GREEN -> drawGuideGreen(w, h, stroke, textMeasurer)
        TrafficSignType.STOP_AHEAD -> drawStopAheadDiamond(w, h, stroke)
        TrafficSignType.SIGNAL_AHEAD -> drawSignalAheadDiamond(w, h, stroke)
        TrafficSignType.WARNING_RIGHT_TURN -> drawRightTurnDiamond(w, h, stroke)
        TrafficSignType.CROSS_ROAD -> drawCrossRoadDiamond(w, h, stroke)
        TrafficSignType.SIDE_ROAD -> drawSideRoadDiamond(w, h, stroke)
      }
    }
  }
}

private fun DrawScope.drawOctagon(
  w: Float,
  h: Float,
  stroke: Float,
  textMeasurer: TextMeasurer,
  showText: Boolean,
) {
  val r = minOf(w, h) * 0.45f
  val cx = w / 2f
  val cy = h / 2f
  val path =
    Path().apply {
      for (i in 0 until 8) {
        val angle = (22.5 + i * 45.0) * PI / 180.0
        val x = cx + r * cos(angle).toFloat()
        val y = cy + r * sin(angle).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
      }
      close()
    }
  drawPath(path, SignRed)
  drawPath(path, SignWhite, style = Stroke(width = stroke * 0.7f, join = StrokeJoin.Round))
  if (showText) {
    drawCenteredLabel(textMeasurer, "STOP", SignWhite, (w * 0.22f).toSp(), cx, cy)
  }
}

private fun DrawScope.drawYieldTriangle(
  w: Float,
  h: Float,
  stroke: Float,
  textMeasurer: TextMeasurer,
  showText: Boolean,
) {
  val pad = w * 0.08f
  val outer =
    Path().apply {
      moveTo(pad, h * 0.14f)
      lineTo(w - pad, h * 0.14f)
      lineTo(w / 2f, h * 0.90f)
      close()
    }
  drawPath(outer, SignRed)
  val inner =
    Path().apply {
      moveTo(pad + stroke * 1.9f, h * 0.22f)
      lineTo(w - pad - stroke * 1.9f, h * 0.22f)
      lineTo(w / 2f, h * 0.77f)
      close()
    }
  drawPath(inner, SignWhite)
  if (showText) {
    drawCenteredLabel(textMeasurer, "YIELD", SignRed, (w * 0.13f).toSp(), w / 2f, h * 0.36f)
  }
}

private fun DrawScope.drawPentagon(w: Float, h: Float, stroke: Float) {
  val path =
    Path().apply {
      moveTo(w / 2f, h * 0.08f)
      lineTo(w * 0.90f, h * 0.42f)
      lineTo(w * 0.78f, h * 0.90f)
      lineTo(w * 0.22f, h * 0.90f)
      lineTo(w * 0.10f, h * 0.42f)
      close()
    }
  drawPath(path, SignYellow)
  drawPath(path, SignBlack, style = Stroke(width = stroke * 0.75f, join = StrokeJoin.Round))
  // Stylized walking figure silhouettes
  drawCircle(SignBlack, radius = w * 0.06f, center = Offset(w * 0.42f, h * 0.42f))
  drawLine(
    SignBlack,
    start = Offset(w * 0.42f, h * 0.48f),
    end = Offset(w * 0.42f, h * 0.67f),
    strokeWidth = stroke * 0.9f,
    cap = StrokeCap.Round,
  )
  drawLine(
    SignBlack,
    start = Offset(w * 0.42f, h * 0.67f),
    end = Offset(w * 0.34f, h * 0.80f),
    strokeWidth = stroke * 0.75f,
    cap = StrokeCap.Round,
  )
  drawLine(
    SignBlack,
    start = Offset(w * 0.42f, h * 0.67f),
    end = Offset(w * 0.50f, h * 0.80f),
    strokeWidth = stroke * 0.75f,
    cap = StrokeCap.Round,
  )
  drawCircle(SignBlack, radius = w * 0.048f, center = Offset(w * 0.61f, h * 0.48f))
  drawLine(
    SignBlack,
    start = Offset(w * 0.61f, h * 0.53f),
    end = Offset(w * 0.61f, h * 0.69f),
    strokeWidth = stroke * 0.8f,
    cap = StrokeCap.Round,
  )
  drawLine(
    SignBlack,
    start = Offset(w * 0.61f, h * 0.69f),
    end = Offset(w * 0.56f, h * 0.80f),
    strokeWidth = stroke * 0.7f,
    cap = StrokeCap.Round,
  )
  drawLine(
    SignBlack,
    start = Offset(w * 0.61f, h * 0.69f),
    end = Offset(w * 0.67f, h * 0.80f),
    strokeWidth = stroke * 0.7f,
    cap = StrokeCap.Round,
  )
}

private fun DrawScope.drawPennant(
  w: Float,
  h: Float,
  stroke: Float,
  textMeasurer: TextMeasurer,
  showText: Boolean,
) {
  val path =
    Path().apply {
      moveTo(w * 0.08f, h * 0.22f)
      lineTo(w * 0.94f, h * 0.50f)
      lineTo(w * 0.08f, h * 0.78f)
      close()
    }
  drawPath(path, SignYellow)
  drawPath(path, SignBlack, style = Stroke(width = stroke * 0.75f, join = StrokeJoin.Round))
  if (showText) {
    val cx = w * 0.36f
    val labelSize = (w * 0.085f).toSp()
    drawCenteredLabel(textMeasurer, "NO", SignBlack, labelSize, cx, h * 0.39f)
    drawCenteredLabel(textMeasurer, "PASSING", SignBlack, labelSize, cx, h * 0.50f)
    drawCenteredLabel(textMeasurer, "ZONE", SignBlack, labelSize, cx, h * 0.61f)
  }
}

private fun DrawScope.drawRailroadCircle(
  w: Float,
  h: Float,
  stroke: Float,
  textMeasurer: TextMeasurer,
) {
  val cx = w / 2f
  val cy = h / 2f
  val r = minOf(w, h) * 0.44f
  drawCircle(SignYellow, radius = r, center = Offset(cx, cy))
  drawCircle(SignBlack, radius = r * 0.94f, center = Offset(cx, cy), style = Stroke(stroke * 0.75f))
  val d = r * 0.66f
  drawLine(SignBlack, Offset(cx - d, cy - d), Offset(cx + d, cy + d), strokeWidth = stroke * 1.1f)
  drawLine(SignBlack, Offset(cx + d, cy - d), Offset(cx - d, cy + d), strokeWidth = stroke * 1.1f)
  drawCenteredLabel(textMeasurer, "R", SignBlack, (w * 0.16f).toSp(), cx - r * 0.46f, cy)
  drawCenteredLabel(textMeasurer, "R", SignBlack, (w * 0.16f).toSp(), cx + r * 0.46f, cy)
}

private fun DrawScope.drawCrossbuck(
  w: Float,
  h: Float,
  stroke: Float,
  textMeasurer: TextMeasurer,
  showText: Boolean,
) {
  val cx = w / 2f
  val cy = h / 2f
  val pad = w * 0.14f
  drawLine(
    SignBlack,
    Offset(pad, pad),
    Offset(w - pad, h - pad),
    strokeWidth = stroke * 3.4f,
    cap = StrokeCap.Square,
  )
  drawLine(
    SignWhite,
    Offset(pad, pad),
    Offset(w - pad, h - pad),
    strokeWidth = stroke * 2.6f,
    cap = StrokeCap.Square,
  )
  if (showText) {
    val labelSize = (w * 0.080f).toSp()
    rotate(degrees = 45f, pivot = Offset(cx, cy)) {
      drawCenteredLabel(textMeasurer, "RAIL   ROAD", SignBlack, labelSize, cx, cy)
    }
  }
  drawLine(
    SignBlack,
    Offset(w - pad, pad),
    Offset(pad, h - pad),
    strokeWidth = stroke * 3.4f,
    cap = StrokeCap.Square,
  )
  drawLine(
    SignWhite,
    Offset(w - pad, pad),
    Offset(pad, h - pad),
    strokeWidth = stroke * 2.6f,
    cap = StrokeCap.Square,
  )
  if (showText) {
    val labelSize = (w * 0.080f).toSp()
    rotate(degrees = -45f, pivot = Offset(cx, cy)) {
      drawCenteredLabel(textMeasurer, "CROSSING", SignBlack, labelSize, cx, cy)
    }
  }
}

private fun DrawScope.drawDiamond(
  w: Float,
  h: Float,
  stroke: Float,
  fill: Color,
  borderColor: Color,
) {
  val pad = w * 0.08f
  val path =
    Path().apply {
      moveTo(w / 2f, pad)
      lineTo(w - pad, h / 2f)
      lineTo(w / 2f, h - pad)
      lineTo(pad, h / 2f)
      close()
    }
  drawPath(path, fill)
  drawPath(path, borderColor, style = Stroke(width = stroke * 0.75f, join = StrokeJoin.Round))
}

private fun DrawScope.drawCurveDiamond(w: Float, h: Float, stroke: Float) {
  drawDiamond(w, h, stroke, SignYellow, SignBlack)
  val path =
    Path().apply {
      moveTo(w * 0.42f, h * 0.72f)
      lineTo(w * 0.42f, h * 0.54f)
      quadraticTo(w * 0.42f, h * 0.42f, w * 0.59f, h * 0.33f)
    }
  drawPath(path, SignBlack, style = Stroke(width = stroke * 1.4f, cap = StrokeCap.Round))
  val head =
    Path().apply {
      moveTo(w * 0.67f, h * 0.29f)
      lineTo(w * 0.51f, h * 0.27f)
      lineTo(w * 0.59f, h * 0.42f)
      close()
    }
  drawPath(head, SignBlack)
}

private fun DrawScope.drawMergeDiamond(w: Float, h: Float, stroke: Float) {
  drawDiamond(w, h, stroke, SignYellow, SignBlack)
  drawLine(
    SignBlack,
    Offset(w * 0.46f, h * 0.72f),
    Offset(w * 0.46f, h * 0.32f),
    strokeWidth = stroke * 1.3f,
    cap = StrokeCap.Round,
  )
  drawLine(
    SignBlack,
    Offset(w * 0.64f, h * 0.62f),
    Offset(w * 0.46f, h * 0.42f),
    strokeWidth = stroke * 1.15f,
    cap = StrokeCap.Round,
  )
  val head =
    Path().apply {
      moveTo(w * 0.46f, h * 0.24f)
      lineTo(w * 0.37f, h * 0.36f)
      lineTo(w * 0.55f, h * 0.36f)
      close()
    }
  drawPath(head, SignBlack)
}

private fun DrawScope.drawSlipperyDiamond(w: Float, h: Float, stroke: Float) {
  drawDiamond(w, h, stroke, SignYellow, SignBlack)
  // Car body silhouette
  drawRoundRect(
    color = SignBlack,
    topLeft = Offset(w * 0.36f, h * 0.27f),
    size = Size(w * 0.28f, h * 0.16f),
    cornerRadius = CornerRadius(w * 0.04f, w * 0.04f),
  )
  // S-curved skid marks
  val leftSkid =
    Path().apply {
      moveTo(w * 0.42f, h * 0.46f)
      cubicTo(w * 0.32f, h * 0.56f, w * 0.52f, h * 0.62f, w * 0.38f, h * 0.74f)
    }
  val rightSkid =
    Path().apply {
      moveTo(w * 0.58f, h * 0.46f)
      cubicTo(w * 0.48f, h * 0.56f, w * 0.68f, h * 0.62f, w * 0.54f, h * 0.74f)
    }
  drawPath(leftSkid, SignBlack, style = Stroke(stroke * 0.85f, cap = StrokeCap.Round))
  drawPath(rightSkid, SignBlack, style = Stroke(stroke * 0.85f, cap = StrokeCap.Round))
}

private fun DrawScope.drawTwoWayDiamond(w: Float, h: Float, stroke: Float) {
  drawDiamond(w, h, stroke, SignYellow, SignBlack)
  // Down arrow left
  drawLine(
    SignBlack,
    Offset(w * 0.39f, h * 0.30f),
    Offset(w * 0.39f, h * 0.66f),
    strokeWidth = stroke * 1.1f,
    cap = StrokeCap.Round,
  )
  val downHead =
    Path().apply {
      moveTo(w * 0.39f, h * 0.73f)
      lineTo(w * 0.32f, h * 0.62f)
      lineTo(w * 0.46f, h * 0.62f)
      close()
    }
  drawPath(downHead, SignBlack)
  // Up arrow right
  drawLine(
    SignBlack,
    Offset(w * 0.61f, h * 0.34f),
    Offset(w * 0.61f, h * 0.70f),
    strokeWidth = stroke * 1.1f,
    cap = StrokeCap.Round,
  )
  val upHead =
    Path().apply {
      moveTo(w * 0.61f, h * 0.27f)
      lineTo(w * 0.54f, h * 0.38f)
      lineTo(w * 0.68f, h * 0.38f)
      close()
    }
  drawPath(upHead, SignBlack)
}

/** Filled triangular arrowhead with its tip at ([tipX], [tipY]), pointing up, right, or down. */
private fun DrawScope.drawArrowHead(tipX: Float, tipY: Float, size: Float, direction: Char) {
  val half = size * 0.55f
  val path =
    Path().apply {
      moveTo(tipX, tipY)
      when (direction) {
        'u' -> { lineTo(tipX - half, tipY + size); lineTo(tipX + half, tipY + size) }
        'd' -> { lineTo(tipX - half, tipY - size); lineTo(tipX + half, tipY - size) }
        else -> { lineTo(tipX - size, tipY - half); lineTo(tipX - size, tipY + half) }
      }
      close()
    }
  drawPath(path, SignBlack)
}

private fun DrawScope.drawStopAheadDiamond(w: Float, h: Float, stroke: Float) {
  drawDiamond(w, h, stroke, SignYellow, SignBlack)
  // Arrow pointing up from a small red octagon, as in the handbook's "Stop Ahead" sign.
  drawLine(SignBlack, Offset(w * 0.5f, h * 0.50f), Offset(w * 0.5f, h * 0.33f), strokeWidth = stroke * 1.2f)
  drawArrowHead(w * 0.5f, h * 0.22f, w * 0.12f, 'u')
  val r = w * 0.11f
  val cx = w * 0.5f
  val cy = h * 0.64f
  val octagon =
    Path().apply {
      for (i in 0 until 8) {
        val angle = (22.5 + i * 45.0) * PI / 180.0
        val x = cx + r * cos(angle).toFloat()
        val y = cy + r * sin(angle).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
      }
      close()
    }
  drawPath(octagon, SignRed)
}

private fun DrawScope.drawSignalAheadDiamond(w: Float, h: Float, stroke: Float) {
  drawDiamond(w, h, stroke, SignYellow, SignBlack)
  val housingW = w * 0.17f
  val housingH = h * 0.42f
  drawRoundRect(
    SignBlack,
    topLeft = Offset(w * 0.5f - housingW / 2f, h * 0.5f - housingH / 2f),
    size = Size(housingW, housingH),
    cornerRadius = CornerRadius(w * 0.03f),
  )
  val lampR = housingW * 0.32f
  listOf(SignRed to 0.37f, SignYellow to 0.5f, SignGreen to 0.63f).forEach { (color, y) ->
    drawCircle(color, radius = lampR, center = Offset(w * 0.5f, h * y))
  }
}

private fun DrawScope.drawRightTurnDiamond(w: Float, h: Float, stroke: Float) {
  drawDiamond(w, h, stroke, SignYellow, SignBlack)
  // A sharp right angle, unlike the smooth arc of the curve sign.
  val path =
    Path().apply {
      moveTo(w * 0.40f, h * 0.72f)
      lineTo(w * 0.40f, h * 0.42f)
      lineTo(w * 0.58f, h * 0.42f)
    }
  drawPath(path, SignBlack, style = Stroke(width = stroke * 1.4f, join = StrokeJoin.Miter))
  drawArrowHead(w * 0.72f, h * 0.42f, w * 0.14f, 'r')
}

private fun DrawScope.drawCrossRoadDiamond(w: Float, h: Float, stroke: Float) {
  drawDiamond(w, h, stroke, SignYellow, SignBlack)
  val thick = stroke * 1.7f
  drawLine(SignBlack, Offset(w * 0.5f, h * 0.24f), Offset(w * 0.5f, h * 0.76f), strokeWidth = thick)
  drawLine(SignBlack, Offset(w * 0.24f, h * 0.5f), Offset(w * 0.76f, h * 0.5f), strokeWidth = thick)
}

private fun DrawScope.drawSideRoadDiamond(w: Float, h: Float, stroke: Float) {
  drawDiamond(w, h, stroke, SignYellow, SignBlack)
  val thick = stroke * 1.7f
  drawLine(SignBlack, Offset(w * 0.46f, h * 0.24f), Offset(w * 0.46f, h * 0.76f), strokeWidth = thick)
  drawLine(SignBlack, Offset(w * 0.46f, h * 0.5f), Offset(w * 0.74f, h * 0.5f), strokeWidth = thick)
}

private fun DrawScope.drawDoNotEnter(
  w: Float,
  h: Float,
  stroke: Float,
  textMeasurer: TextMeasurer,
  showText: Boolean,
) {
  val pad = w * 0.08f
  drawRoundRect(
    color = SignWhite,
    topLeft = Offset(pad, pad),
    size = Size(w - 2 * pad, h - 2 * pad),
    cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
  )
  drawRoundRect(
    color = SignBlack,
    topLeft = Offset(pad, pad),
    size = Size(w - 2 * pad, h - 2 * pad),
    cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
    style = Stroke(stroke * 0.6f),
  )
  val r = minOf(w, h) * 0.36f
  drawCircle(SignRed, radius = r, center = Offset(w / 2f, h / 2f))
  drawRect(
    color = SignWhite,
    topLeft = Offset(w / 2f - r * 0.70f, h / 2f - r * 0.16f),
    size = Size(r * 1.40f, r * 0.32f),
  )
  if (showText) {
    val labelSize = (w * 0.092f).toSp()
    drawCenteredLabel(textMeasurer, "DO NOT", SignWhite, labelSize, w / 2f, h / 2f - r * 0.44f)
    drawCenteredLabel(textMeasurer, "ENTER", SignWhite, labelSize, w / 2f, h / 2f + r * 0.44f)
  }
}

private fun DrawScope.drawRegulatoryRect(
  w: Float,
  h: Float,
  stroke: Float,
  textMeasurer: TextMeasurer,
) {
  val left = w * 0.16f
  val top = h * 0.08f
  val rectW = w * 0.68f
  val rectH = h * 0.84f
  drawRoundRect(
    color = SignWhite,
    topLeft = Offset(left, top),
    size = Size(rectW, rectH),
    cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
  )
  drawRoundRect(
    color = SignBlack,
    topLeft = Offset(left, top),
    size = Size(rectW, rectH),
    cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
    style = Stroke(stroke * 0.75f),
  )
  drawCenteredLabel(textMeasurer, "SPEED", SignBlack, (w * 0.10f).toSp(), w / 2f, h * 0.30f)
  drawCenteredLabel(textMeasurer, "LIMIT", SignBlack, (w * 0.10f).toSp(), w / 2f, h * 0.44f)
  drawCenteredLabel(textMeasurer, "50", SignBlack, (w * 0.22f).toSp(), w / 2f, h * 0.67f)
}

private fun DrawScope.drawGuideGreen(
  w: Float,
  h: Float,
  stroke: Float,
  textMeasurer: TextMeasurer,
) {
  val left = w * 0.06f
  val top = h * 0.22f
  val rectW = w * 0.88f
  val rectH = h * 0.56f
  drawRoundRect(
    color = SignGreen,
    topLeft = Offset(left, top),
    size = Size(rectW, rectH),
    cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
  )
  drawRoundRect(
    color = SignWhite,
    topLeft = Offset(left + stroke * 0.6f, top + stroke * 0.6f),
    size = Size(rectW - stroke * 1.2f, rectH - stroke * 1.2f),
    cornerRadius = CornerRadius(w * 0.04f, w * 0.04f),
    style = Stroke(stroke * 0.5f),
  )
  drawCenteredLabel(textMeasurer, "EXIT 14", SignWhite, (w * 0.13f).toSp(), w / 2f, h * 0.43f)
  drawCenteredLabel(textMeasurer, "RALEIGH", SignWhite, (w * 0.11f).toSp(), w / 2f, h * 0.60f)
}

private fun DrawScope.drawCenteredLabel(
  textMeasurer: TextMeasurer,
  text: String,
  color: Color,
  fontSize: androidx.compose.ui.unit.TextUnit,
  cx: Float,
  cy: Float,
) {
  val result =
    textMeasurer.measure(
      text = text,
      style = TextStyle(color = color, fontSize = fontSize, fontWeight = FontWeight.ExtraBold),
    )
  drawText(
    textLayoutResult = result,
    topLeft = Offset(cx - result.size.width / 2f, cy - result.size.height / 2f),
  )
}
