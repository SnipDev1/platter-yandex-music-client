// Subset of Material Icons (Apache 2.0) extracted from material-icons-extended 1.7.3
// to avoid bundling the 37 MB full extended icon set in Desktop distributions and Android builds.
package androidx.compose.material.icons.rounded

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.materialIcon
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes

private var _addToQueue: ImageVector? = null
val Icons.Rounded.AddToQueue: ImageVector
    get() = _addToQueue ?: materialIcon(name = "Rounded.AddToQueue") {
        addPath(
            pathData = addPathNodes("M21.0,3.0 L3.0,3.0 c-1.1,0.0,-2.0,0.9,-2.0,2.0 v12.0 c0.0,1.1,0.9,2.0,2.0,2.0 h5.0 v1.0 c0.0,0.55,0.45,1.0,1.0,1.0 h6.0 c0.55,0.0,1.0,-0.45,1.0,-1.0 v-1.0 h5.0 c1.1,0.0,2.0,-0.9,2.0,-2.0 L23.0,5.0 c0.0,-1.11,-0.9,-2.0,-2.0,-2.0 Z M20.0,17.0 L4.0,17.0 c-0.55,0.0,-1.0,-0.45,-1.0,-1.0 L3.0,6.0 c0.0,-0.55,0.45,-1.0,1.0,-1.0 h16.0 c0.55,0.0,1.0,0.45,1.0,1.0 v10.0 c0.0,0.55,-0.45,1.0,-1.0,1.0 Z M16.0,11.0 c0.0,0.55,-0.45,1.0,-1.0,1.0 h-2.0 v2.0 c0.0,0.55,-0.45,1.0,-1.0,1.0 s-1.0,-0.45,-1.0,-1.0 v-2.0 L9.0,12.0 c-0.55,0.0,-1.0,-0.45,-1.0,-1.0 s0.45,-1.0,1.0,-1.0 h2.0 L11.0,8.0 c0.0,-0.55,0.45,-1.0,1.0,-1.0 s1.0,0.45,1.0,1.0 v2.0 h2.0 c0.55,0.0,1.0,0.45,1.0,1.0 Z"),
            fill = SolidColor(Color.Black),
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1.0f,
        )
    }.also { _addToQueue = it }

private var _album: ImageVector? = null
val Icons.Rounded.Album: ImageVector
    get() = _album ?: materialIcon(name = "Rounded.Album") {
        addPath(
            pathData = addPathNodes("M12.0,2.0 C6.48,2.0,2.0,6.48,2.0,12.0 s4.48,10.0,10.0,10.0 s10.0,-4.48,10.0,-10.0 S17.52,2.0,12.0,2.0 Z M12.0,16.5 c-2.49,0.0,-4.5,-2.01,-4.5,-4.5 S9.51,7.5,12.0,7.5 s4.5,2.01,4.5,4.5 s-2.01,4.5,-4.5,4.5 Z M12.0,11.0 c-0.55,0.0,-1.0,0.45,-1.0,1.0 s0.45,1.0,1.0,1.0 s1.0,-0.45,1.0,-1.0 s-0.45,-1.0,-1.0,-1.0 Z"),
            fill = SolidColor(Color.Black),
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1.0f,
        )
    }.also { _album = it }

private var _autoAwesome: ImageVector? = null
val Icons.Rounded.AutoAwesome: ImageVector
    get() = _autoAwesome ?: materialIcon(name = "Rounded.AutoAwesome") {
        addPath(
            pathData = addPathNodes("M19.46,8.0 l0.79,-1.75 L22.0,5.46 c0.39,-0.18,0.39,-0.73,0.0,-0.91 l-1.75,-0.79 L19.46,2.0 c-0.18,-0.39,-0.73,-0.39,-0.91,0.0 l-0.79,1.75 L16.0,4.54 c-0.39,0.18,-0.39,0.73,0.0,0.91 l1.75,0.79 L18.54,8.0 C18.72,8.39,19.28,8.39,19.46,8.0 Z M11.5,9.5 L9.91,6.0 C9.56,5.22,8.44,5.22,8.09,6.0 L6.5,9.5 L3.0,11.09 c-0.78,0.36,-0.78,1.47,0.0,1.82 l3.5,1.59 L8.09,18.0 c0.36,0.78,1.47,0.78,1.82,0.0 l1.59,-3.5 l3.5,-1.59 c0.78,-0.36,0.78,-1.47,0.0,-1.82 L11.5,9.5 Z M18.54,16.0 l-0.79,1.75 L16.0,18.54 c-0.39,0.18,-0.39,0.73,0.0,0.91 l1.75,0.79 L18.54,22.0 c0.18,0.39,0.73,0.39,0.91,0.0 l0.79,-1.75 L22.0,19.46 c0.39,-0.18,0.39,-0.73,0.0,-0.91 l-1.75,-0.79 L19.46,16.0 C19.28,15.61,18.72,15.61,18.54,16.0 Z"),
            fill = SolidColor(Color.Black),
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1.0f,
        )
    }.also { _autoAwesome = it }

private var _bookmarkAdd: ImageVector? = null
val Icons.Rounded.BookmarkAdd: ImageVector
    get() = _bookmarkAdd ?: materialIcon(name = "Rounded.BookmarkAdd") {
        addPath(
            pathData = addPathNodes("M21.0,6.0 c0.0,0.55,-0.45,1.0,-1.0,1.0 h-1.0 v1.0 c0.0,0.55,-0.45,1.0,-1.0,1.0 s-1.0,-0.45,-1.0,-1.0 V7.0 h-1.0 c-0.55,0.0,-1.0,-0.45,-1.0,-1.0 s0.45,-1.0,1.0,-1.0 h1.0 V4.0 c0.0,-0.55,0.45,-1.0,1.0,-1.0 s1.0,0.45,1.0,1.0 v1.0 h1.0 C20.55,5.0,21.0,5.45,21.0,6.0 Z M19.0,19.48 c0.0,0.72,-0.73,1.2,-1.39,0.92 L12.0,18.0 l-5.61,2.4 C5.73,20.69,5.0,20.2,5.0,19.48 V5.0 c0.0,-1.1,0.9,-2.0,2.0,-2.0 l7.0,0.0 c-0.63,0.84,-1.0,1.87,-1.0,3.0 c0.0,2.76,2.24,5.0,5.0,5.0 c0.34,0.0,0.68,-0.03,1.0,-0.1 V19.48 Z"),
            fill = SolidColor(Color.Black),
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1.0f,
        )
    }.also { _bookmarkAdd = it }

private var _computer: ImageVector? = null
val Icons.Rounded.Computer: ImageVector
    get() = _computer ?: materialIcon(name = "Rounded.Computer") {
        addPath(
            pathData = addPathNodes("M20.0,18.0 c1.1,0.0,1.99,-0.9,1.99,-2.0 L22.0,6.0 c0.0,-1.1,-0.9,-2.0,-2.0,-2.0 H4.0 c-1.1,0.0,-2.0,0.9,-2.0,2.0 v10.0 c0.0,1.1,0.9,2.0,2.0,2.0 H1.0 c-0.55,0.0,-1.0,0.45,-1.0,1.0 s0.45,1.0,1.0,1.0 h22.0 c0.55,0.0,1.0,-0.45,1.0,-1.0 s-0.45,-1.0,-1.0,-1.0 h-3.0 Z M5.0,6.0 h14.0 c0.55,0.0,1.0,0.45,1.0,1.0 v8.0 c0.0,0.55,-0.45,1.0,-1.0,1.0 H5.0 c-0.55,0.0,-1.0,-0.45,-1.0,-1.0 V7.0 c0.0,-0.55,0.45,-1.0,1.0,-1.0 Z"),
            fill = SolidColor(Color.Black),
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1.0f,
        )
    }.also { _computer = it }

private var _contentCopy: ImageVector? = null
val Icons.Rounded.ContentCopy: ImageVector
    get() = _contentCopy ?: materialIcon(name = "Rounded.ContentCopy") {
        addPath(
            pathData = addPathNodes("M15.0,20.0 H5.0 V7.0 c0.0,-0.55,-0.45,-1.0,-1.0,-1.0 h0.0 C3.45,6.0,3.0,6.45,3.0,7.0 v13.0 c0.0,1.1,0.9,2.0,2.0,2.0 h10.0 c0.55,0.0,1.0,-0.45,1.0,-1.0 v0.0 C16.0,20.45,15.55,20.0,15.0,20.0 Z M20.0,16.0 V4.0 c0.0,-1.1,-0.9,-2.0,-2.0,-2.0 H9.0 C7.9,2.0,7.0,2.9,7.0,4.0 v12.0 c0.0,1.1,0.9,2.0,2.0,2.0 h9.0 C19.1,18.0,20.0,17.1,20.0,16.0 Z M18.0,16.0 H9.0 V4.0 h9.0 V16.0 Z"),
            fill = SolidColor(Color.Black),
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1.0f,
        )
    }.also { _contentCopy = it }

private var _contentPaste: ImageVector? = null
val Icons.Rounded.ContentPaste: ImageVector
    get() = _contentPaste ?: materialIcon(name = "Rounded.ContentPaste") {
        addPath(
            pathData = addPathNodes("M19.0,2.0 h-4.18 C14.4,0.84,13.3,0.0,12.0,0.0 S9.6,0.84,9.18,2.0 L5.0,2.0 c-1.1,0.0,-2.0,0.9,-2.0,2.0 v16.0 c0.0,1.1,0.9,2.0,2.0,2.0 h14.0 c1.1,0.0,2.0,-0.9,2.0,-2.0 L21.0,4.0 c0.0,-1.1,-0.9,-2.0,-2.0,-2.0 Z M12.0,2.0 c0.55,0.0,1.0,0.45,1.0,1.0 s-0.45,1.0,-1.0,1.0 s-1.0,-0.45,-1.0,-1.0 s0.45,-1.0,1.0,-1.0 Z M18.0,20.0 L6.0,20.0 c-0.55,0.0,-1.0,-0.45,-1.0,-1.0 L5.0,5.0 c0.0,-0.55,0.45,-1.0,1.0,-1.0 h1.0 v1.0 c0.0,1.1,0.9,2.0,2.0,2.0 h6.0 c1.1,0.0,2.0,-0.9,2.0,-2.0 L17.0,4.0 h1.0 c0.55,0.0,1.0,0.45,1.0,1.0 v14.0 c0.0,0.55,-0.45,1.0,-1.0,1.0 Z"),
            fill = SolidColor(Color.Black),
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1.0f,
        )
    }.also { _contentPaste = it }

private var _deleteOutline: ImageVector? = null
val Icons.Rounded.DeleteOutline: ImageVector
    get() = _deleteOutline ?: materialIcon(name = "Rounded.DeleteOutline") {
        addPath(
            pathData = addPathNodes("M6.0,19.0 c0.0,1.1,0.9,2.0,2.0,2.0 h8.0 c1.1,0.0,2.0,-0.9,2.0,-2.0 L18.0,9.0 c0.0,-1.1,-0.9,-2.0,-2.0,-2.0 L8.0,7.0 c-1.1,0.0,-2.0,0.9,-2.0,2.0 v10.0 Z M9.0,9.0 h6.0 c0.55,0.0,1.0,0.45,1.0,1.0 v8.0 c0.0,0.55,-0.45,1.0,-1.0,1.0 L9.0,19.0 c-0.55,0.0,-1.0,-0.45,-1.0,-1.0 v-8.0 c0.0,-0.55,0.45,-1.0,1.0,-1.0 Z M15.5,4.0 l-0.71,-0.71 c-0.18,-0.18,-0.44,-0.29,-0.7,-0.29 L9.91,3.0 c-0.26,0.0,-0.52,0.11,-0.7,0.29 L8.5,4.0 L6.0,4.0 c-0.55,0.0,-1.0,0.45,-1.0,1.0 s0.45,1.0,1.0,1.0 h12.0 c0.55,0.0,1.0,-0.45,1.0,-1.0 s-0.45,-1.0,-1.0,-1.0 h-2.5 Z"),
            fill = SolidColor(Color.Black),
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1.0f,
        )
    }.also { _deleteOutline = it }

private var _download: ImageVector? = null
val Icons.Rounded.Download: ImageVector
    get() = _download ?: materialIcon(name = "Rounded.Download") {
        addPath(
            pathData = addPathNodes("M16.59,9.0 H15.0 V4.0 c0.0,-0.55,-0.45,-1.0,-1.0,-1.0 h-4.0 c-0.55,0.0,-1.0,0.45,-1.0,1.0 v5.0 H7.41 c-0.89,0.0,-1.34,1.08,-0.71,1.71 l4.59,4.59 c0.39,0.39,1.02,0.39,1.41,0.0 l4.59,-4.59 c0.63,-0.63,0.19,-1.71,-0.7,-1.71 Z M5.0,19.0 c0.0,0.55,0.45,1.0,1.0,1.0 h12.0 c0.55,0.0,1.0,-0.45,1.0,-1.0 s-0.45,-1.0,-1.0,-1.0 H6.0 c-0.55,0.0,-1.0,0.45,-1.0,1.0 Z"),
            fill = SolidColor(Color.Black),
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1.0f,
        )
    }.also { _download = it }

private var _dragHandle: ImageVector? = null
val Icons.Rounded.DragHandle: ImageVector
    get() = _dragHandle ?: materialIcon(name = "Rounded.DragHandle") {
        addPath(
            pathData = addPathNodes("M19.0,9.0 H5.0 c-0.55,0.0,-1.0,0.45,-1.0,1.0 s0.45,1.0,1.0,1.0 h14.0 c0.55,0.0,1.0,-0.45,1.0,-1.0 s-0.45,-1.0,-1.0,-1.0 Z M5.0,15.0 h14.0 c0.55,0.0,1.0,-0.45,1.0,-1.0 s-0.45,-1.0,-1.0,-1.0 H5.0 c-0.55,0.0,-1.0,0.45,-1.0,1.0 s0.45,1.0,1.0,1.0 Z"),
            fill = SolidColor(Color.Black),
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1.0f,
        )
    }.also { _dragHandle = it }

private var _expandLess: ImageVector? = null
val Icons.Rounded.ExpandLess: ImageVector
    get() = _expandLess ?: materialIcon(name = "Rounded.ExpandLess") {
        addPath(
            pathData = addPathNodes("M11.29,8.71 L6.7,13.3 c-0.39,0.39,-0.39,1.02,0.0,1.41 c0.39,0.39,1.02,0.39,1.41,0.0 L12.0,10.83 l3.88,3.88 c0.39,0.39,1.02,0.39,1.41,0.0 c0.39,-0.39,0.39,-1.02,0.0,-1.41 L12.7,8.71 c-0.38,-0.39,-1.02,-0.39,-1.41,0.0 Z"),
            fill = SolidColor(Color.Black),
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1.0f,
        )
    }.also { _expandLess = it }

private var _expandMore: ImageVector? = null
val Icons.Rounded.ExpandMore: ImageVector
    get() = _expandMore ?: materialIcon(name = "Rounded.ExpandMore") {
        addPath(
            pathData = addPathNodes("M15.88,9.29 L12.0,13.17 L8.12,9.29 c-0.39,-0.39,-1.02,-0.39,-1.41,0.0 c-0.39,0.39,-0.39,1.02,0.0,1.41 l4.59,4.59 c0.39,0.39,1.02,0.39,1.41,0.0 l4.59,-4.59 c0.39,-0.39,0.39,-1.02,0.0,-1.41 c-0.39,-0.38,-1.03,-0.39,-1.42,0.0 Z"),
            fill = SolidColor(Color.Black),
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1.0f,
        )
    }.also { _expandMore = it }

private var _graphicEq: ImageVector? = null
val Icons.Rounded.GraphicEq: ImageVector
    get() = _graphicEq ?: materialIcon(name = "Rounded.GraphicEq") {
        addPath(
            pathData = addPathNodes("M8.0,18.0 c0.55,0.0,1.0,-0.45,1.0,-1.0 L9.0,7.0 c0.0,-0.55,-0.45,-1.0,-1.0,-1.0 s-1.0,0.45,-1.0,1.0 v10.0 c0.0,0.55,0.45,1.0,1.0,1.0 Z M12.0,22.0 c0.55,0.0,1.0,-0.45,1.0,-1.0 L13.0,3.0 c0.0,-0.55,-0.45,-1.0,-1.0,-1.0 s-1.0,0.45,-1.0,1.0 v18.0 c0.0,0.55,0.45,1.0,1.0,1.0 Z M4.0,14.0 c0.55,0.0,1.0,-0.45,1.0,-1.0 v-2.0 c0.0,-0.55,-0.45,-1.0,-1.0,-1.0 s-1.0,0.45,-1.0,1.0 v2.0 c0.0,0.55,0.45,1.0,1.0,1.0 Z M16.0,18.0 c0.55,0.0,1.0,-0.45,1.0,-1.0 L17.0,7.0 c0.0,-0.55,-0.45,-1.0,-1.0,-1.0 s-1.0,0.45,-1.0,1.0 v10.0 c0.0,0.55,0.45,1.0,1.0,1.0 Z M19.0,11.0 v2.0 c0.0,0.55,0.45,1.0,1.0,1.0 s1.0,-0.45,1.0,-1.0 v-2.0 c0.0,-0.55,-0.45,-1.0,-1.0,-1.0 s-1.0,0.45,-1.0,1.0 Z"),
            fill = SolidColor(Color.Black),
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1.0f,
        )
    }.also { _graphicEq = it }

private var _groups: ImageVector? = null
val Icons.Rounded.Groups: ImageVector
    get() = _groups ?: materialIcon(name = "Rounded.Groups") {
        addPath(
            pathData = addPathNodes("M12.0,12.75 c1.63,0.0,3.07,0.39,4.24,0.9 c1.08,0.48,1.76,1.56,1.76,2.73 L18.0,17.0 c0.0,0.55,-0.45,1.0,-1.0,1.0 H7.0 c-0.55,0.0,-1.0,-0.45,-1.0,-1.0 l0.0,-0.61 c0.0,-1.18,0.68,-2.26,1.76,-2.73 C8.93,13.14,10.37,12.75,12.0,12.75 Z M4.0,13.0 c1.1,0.0,2.0,-0.9,2.0,-2.0 c0.0,-1.1,-0.9,-2.0,-2.0,-2.0 s-2.0,0.9,-2.0,2.0 C2.0,12.1,2.9,13.0,4.0,13.0 Z M5.13,14.1 C4.76,14.04,4.39,14.0,4.0,14.0 c-0.99,0.0,-1.93,0.21,-2.78,0.58 C0.48,14.9,0.0,15.62,0.0,16.43 L0.0,17.0 c0.0,0.55,0.45,1.0,1.0,1.0 l3.5,0.0 v-1.61 C4.5,15.56,4.73,14.78,5.13,14.1 Z M20.0,13.0 c1.1,0.0,2.0,-0.9,2.0,-2.0 c0.0,-1.1,-0.9,-2.0,-2.0,-2.0 s-2.0,0.9,-2.0,2.0 C18.0,12.1,18.9,13.0,20.0,13.0 Z M24.0,16.43 c0.0,-0.81,-0.48,-1.53,-1.22,-1.85 C21.93,14.21,20.99,14.0,20.0,14.0 c-0.39,0.0,-0.76,0.04,-1.13,0.1 c0.4,0.68,0.63,1.46,0.63,2.29 V18.0 l3.5,0.0 c0.55,0.0,1.0,-0.45,1.0,-1.0 L24.0,16.43 Z M12.0,6.0 c1.66,0.0,3.0,1.34,3.0,3.0 c0.0,1.66,-1.34,3.0,-3.0,3.0 s-3.0,-1.34,-3.0,-3.0 C9.0,7.34,10.34,6.0,12.0,6.0 Z"),
            fill = SolidColor(Color.Black),
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1.0f,
        )
    }.also { _groups = it }

private var _history: ImageVector? = null
val Icons.Rounded.History: ImageVector
    get() = _history ?: materialIcon(name = "Rounded.History") {
        addPath(
            pathData = addPathNodes("M13.26,3.0 C8.17,2.86,4.0,6.95,4.0,12.0 L2.21,12.0 c-0.45,0.0,-0.67,0.54,-0.35,0.85 l2.79,2.8 c0.2,0.2,0.51,0.2,0.71,0.0 l2.79,-2.8 c0.31,-0.31,0.09,-0.85,-0.36,-0.85 L6.0,12.0 c0.0,-3.9,3.18,-7.05,7.1,-7.0 c3.72,0.05,6.85,3.18,6.9,6.9 c0.05,3.91,-3.1,7.1,-7.0,7.1 c-1.61,0.0,-3.1,-0.55,-4.28,-1.48 c-0.4,-0.31,-0.96,-0.28,-1.32,0.08 c-0.42,0.42,-0.39,1.13,0.08,1.49 C9.0,20.29,10.91,21.0,13.0,21.0 c5.05,0.0,9.14,-4.17,9.0,-9.26 c-0.13,-4.69,-4.05,-8.61,-8.74,-8.74 Z M12.75,8.0 c-0.41,0.0,-0.75,0.34,-0.75,0.75 v3.68 c0.0,0.35,0.19,0.68,0.49,0.86 l3.12,1.85 c0.36,0.21,0.82,0.09,1.03,-0.26 c0.21,-0.36,0.09,-0.82,-0.26,-1.03 l-2.88,-1.71 v-3.4 c0.0,-0.4,-0.34,-0.74,-0.75,-0.74 Z"),
            fill = SolidColor(Color.Black),
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1.0f,
        )
    }.also { _history = it }

private var _image: ImageVector? = null
val Icons.Rounded.Image: ImageVector
    get() = _image ?: materialIcon(name = "Rounded.Image") {
        addPath(
            pathData = addPathNodes("M21.0,19.0 V5.0 c0.0,-1.1,-0.9,-2.0,-2.0,-2.0 H5.0 c-1.1,0.0,-2.0,0.9,-2.0,2.0 v14.0 c0.0,1.1,0.9,2.0,2.0,2.0 h14.0 c1.1,0.0,2.0,-0.9,2.0,-2.0 Z M8.9,13.98 l2.1,2.53 l3.1,-3.99 c0.2,-0.26,0.6,-0.26,0.8,0.01 l3.51,4.68 c0.25,0.33,0.01,0.8,-0.4,0.8 H6.02 c-0.42,0.0,-0.65,-0.48,-0.39,-0.81 L8.12,14.0 c0.19,-0.26,0.57,-0.27,0.78,-0.02 Z"),
            fill = SolidColor(Color.Black),
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1.0f,
        )
    }.also { _image = it }

private var _key: ImageVector? = null
val Icons.Rounded.Key: ImageVector
    get() = _key ?: materialIcon(name = "Rounded.Key") {
        addPath(
            pathData = addPathNodes("M20.59,10.0 h-7.94 C11.7,7.31,8.89,5.5,5.77,6.12 c-2.29,0.46,-4.15,2.3,-4.63,4.58 C0.32,14.58,3.26,18.0,7.0,18.0 c2.61,0.0,4.83,-1.67,5.65,-4.0 H13.0 l1.29,1.29 c0.39,0.39,1.02,0.39,1.41,0.0 L17.0,14.0 l1.29,1.29 c0.39,0.39,1.03,0.39,1.42,0.0 l2.59,-2.61 c0.39,-0.39,0.39,-1.03,-0.01,-1.42 l-0.99,-0.97 C21.1,10.1,20.85,10.0,20.59,10.0 Z M7.0,15.0 c-1.65,0.0,-3.0,-1.35,-3.0,-3.0 c0.0,-1.65,1.35,-3.0,3.0,-3.0 s3.0,1.35,3.0,3.0 C10.0,13.65,8.65,15.0,7.0,15.0 Z"),
            fill = SolidColor(Color.Black),
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1.0f,
        )
    }.also { _key = it }

private var _libraryMusic: ImageVector? = null
val Icons.Rounded.LibraryMusic: ImageVector
    get() = _libraryMusic ?: materialIcon(name = "Rounded.LibraryMusic") {
        addPath(
            pathData = addPathNodes("M20.0,2.0 L8.0,2.0 c-1.1,0.0,-2.0,0.9,-2.0,2.0 v12.0 c0.0,1.1,0.9,2.0,2.0,2.0 h12.0 c1.1,0.0,2.0,-0.9,2.0,-2.0 L22.0,4.0 c0.0,-1.1,-0.9,-2.0,-2.0,-2.0 Z M17.0,7.0 h-2.0 v5.37 c0.0,1.27,-0.9,2.44,-2.16,2.6 c-1.69,0.23,-3.11,-1.25,-2.8,-2.95 c0.2,-1.1,1.18,-1.95,2.3,-2.02 c0.63,-0.04,1.2,0.16,1.66,0.51 L14.0,6.0 c0.0,-0.55,0.45,-1.0,1.0,-1.0 h2.0 c0.55,0.0,1.0,0.45,1.0,1.0 s-0.45,1.0,-1.0,1.0 Z M3.0,6.0 c-0.55,0.0,-1.0,0.45,-1.0,1.0 v13.0 c0.0,1.1,0.9,2.0,2.0,2.0 h13.0 c0.55,0.0,1.0,-0.45,1.0,-1.0 s-0.45,-1.0,-1.0,-1.0 L5.0,20.0 c-0.55,0.0,-1.0,-0.45,-1.0,-1.0 L4.0,7.0 c0.0,-0.55,-0.45,-1.0,-1.0,-1.0 Z"),
            fill = SolidColor(Color.Black),
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1.0f,
        )
    }.also { _libraryMusic = it }

private var _lyrics: ImageVector? = null
val Icons.Rounded.Lyrics: ImageVector
    get() = _lyrics ?: materialIcon(name = "Rounded.Lyrics") {
        addPath(
            pathData = addPathNodes("M6.5,2.0 H17.5 C18.88,2.0,20.0,3.12,20.0,4.5 V19.5 C20.0,20.88,18.88,22.0,17.5,22.0 H6.5 C5.12,22.0,4.0,20.88,4.0,19.5 V4.5 C4.0,3.12,5.12,2.0,6.5,2.0 Z M7.0,4.0 H17.0 C17.55,4.0,18.0,4.45,18.0,5.0 V19.0 C18.0,19.55,17.55,20.0,17.0,20.0 H7.0 C6.45,20.0,6.0,19.55,6.0,19.0 V5.0 C6.0,4.45,6.45,4.0,7.0,4.0 Z"),
            fill = SolidColor(Color.Black),
            pathFillType = PathFillType.EvenOdd,
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1.0f,
        )
        addPath(
            pathData = addPathNodes("M8.9,7.5 H15.1 C15.6,7.5,16.0,7.9,16.0,8.4 C16.0,8.9,15.6,9.3,15.1,9.3 H8.9 C8.4,9.3,8.0,8.9,8.0,8.4 C8.0,7.9,8.4,7.5,8.9,7.5 Z M8.9,11.1 H15.1 C15.6,11.1,16.0,11.5,16.0,12.0 C16.0,12.5,15.6,12.9,15.1,12.9 H8.9 C8.4,12.9,8.0,12.5,8.0,12.0 C8.0,11.5,8.4,11.1,8.9,11.1 Z M8.9,14.7 H12.6 C13.1,14.7,13.5,15.1,13.5,15.6 C13.5,16.1,13.1,16.5,12.6,16.5 H8.9 C8.4,16.5,8.0,16.1,8.0,15.6 C8.0,15.1,8.4,14.7,8.9,14.7 Z"),
            fill = SolidColor(Color.Black),
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1.0f,
        )
    }.also { _lyrics = it }

private var _moreHoriz: ImageVector? = null
val Icons.Rounded.MoreHoriz: ImageVector
    get() = _moreHoriz ?: materialIcon(name = "Rounded.MoreHoriz") {
        addPath(
            pathData = addPathNodes("M6.0,10.0 c-1.1,0.0,-2.0,0.9,-2.0,2.0 s0.9,2.0,2.0,2.0 s2.0,-0.9,2.0,-2.0 s-0.9,-2.0,-2.0,-2.0 Z M18.0,10.0 c-1.1,0.0,-2.0,0.9,-2.0,2.0 s0.9,2.0,2.0,2.0 s2.0,-0.9,2.0,-2.0 s-0.9,-2.0,-2.0,-2.0 Z M12.0,10.0 c-1.1,0.0,-2.0,0.9,-2.0,2.0 s0.9,2.0,2.0,2.0 s2.0,-0.9,2.0,-2.0 s-0.9,-2.0,-2.0,-2.0 Z"),
            fill = SolidColor(Color.Black),
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1.0f,
        )
    }.also { _moreHoriz = it }

private var _musicNote: ImageVector? = null
val Icons.Rounded.MusicNote: ImageVector
    get() = _musicNote ?: materialIcon(name = "Rounded.MusicNote") {
        addPath(
            pathData = addPathNodes("M12.0,5.0 v8.55 c-0.94,-0.54,-2.1,-0.75,-3.33,-0.32 c-1.34,0.48,-2.37,1.67,-2.61,3.07 c-0.46,2.74,1.86,5.08,4.59,4.65 c1.96,-0.31,3.35,-2.11,3.35,-4.1 V7.0 h2.0 c1.1,0.0,2.0,-0.9,2.0,-2.0 s-0.9,-2.0,-2.0,-2.0 h-2.0 c-1.1,0.0,-2.0,0.9,-2.0,2.0 Z"),
            fill = SolidColor(Color.Black),
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1.0f,
        )
    }.also { _musicNote = it }

private var _openInBrowser: ImageVector? = null
val Icons.Rounded.OpenInBrowser: ImageVector
    get() = _openInBrowser ?: materialIcon(name = "Rounded.OpenInBrowser") {
        addPath(
            pathData = addPathNodes("M19.0,4.0 L5.0,4.0 c-1.11,0.0,-2.0,0.9,-2.0,2.0 v12.0 c0.0,1.1,0.9,2.0,2.0,2.0 h3.0 c0.55,0.0,1.0,-0.45,1.0,-1.0 s-0.45,-1.0,-1.0,-1.0 L5.0,18.0 L5.0,8.0 h14.0 v10.0 h-3.0 c-0.55,0.0,-1.0,0.45,-1.0,1.0 s0.45,1.0,1.0,1.0 h3.0 c1.1,0.0,2.0,-0.9,2.0,-2.0 L21.0,6.0 c0.0,-1.1,-0.89,-2.0,-2.0,-2.0 Z M11.65,10.35 l-2.79,2.79 c-0.32,0.32,-0.1,0.86,0.35,0.86 L11.0,14.0 v5.0 c0.0,0.55,0.45,1.0,1.0,1.0 s1.0,-0.45,1.0,-1.0 v-5.0 h1.79 c0.45,0.0,0.67,-0.54,0.35,-0.85 l-2.79,-2.79 c-0.19,-0.2,-0.51,-0.2,-0.7,-0.01 Z"),
            fill = SolidColor(Color.Black),
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1.0f,
        )
    }.also { _openInBrowser = it }

private var _pause: ImageVector? = null
val Icons.Rounded.Pause: ImageVector
    get() = _pause ?: materialIcon(name = "Rounded.Pause") {
        addPath(
            pathData = addPathNodes("M8.0,19.0 c1.1,0.0,2.0,-0.9,2.0,-2.0 L10.0,7.0 c0.0,-1.1,-0.9,-2.0,-2.0,-2.0 s-2.0,0.9,-2.0,2.0 v10.0 c0.0,1.1,0.9,2.0,2.0,2.0 Z M14.0,7.0 v10.0 c0.0,1.1,0.9,2.0,2.0,2.0 s2.0,-0.9,2.0,-2.0 L18.0,7.0 c0.0,-1.1,-0.9,-2.0,-2.0,-2.0 s-2.0,0.9,-2.0,2.0 Z"),
            fill = SolidColor(Color.Black),
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1.0f,
        )
    }.also { _pause = it }

private var _phoneAndroid: ImageVector? = null
val Icons.Rounded.PhoneAndroid: ImageVector
    get() = _phoneAndroid ?: materialIcon(name = "Rounded.PhoneAndroid") {
        addPath(
            pathData = addPathNodes("M16.0,1.0 L8.0,1.0 C6.34,1.0,5.0,2.34,5.0,4.0 v16.0 c0.0,1.66,1.34,3.0,3.0,3.0 h8.0 c1.66,0.0,3.0,-1.34,3.0,-3.0 L19.0,4.0 c0.0,-1.66,-1.34,-3.0,-3.0,-3.0 Z M13.5,21.0 h-3.0 c-0.28,0.0,-0.5,-0.22,-0.5,-0.5 s0.22,-0.5,0.5,-0.5 h3.0 c0.28,0.0,0.5,0.22,0.5,0.5 s-0.22,0.5,-0.5,0.5 Z M17.0,18.0 L7.0,18.0 L7.0,4.0 h10.0 v14.0 Z"),
            fill = SolidColor(Color.Black),
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1.0f,
        )
    }.also { _phoneAndroid = it }

private var _photoLibrary: ImageVector? = null
val Icons.Rounded.PhotoLibrary: ImageVector
    get() = _photoLibrary ?: materialIcon(name = "Rounded.PhotoLibrary") {
        addPath(
            pathData = addPathNodes("M22.0,16.0 L22.0,4.0 c0.0,-1.1,-0.9,-2.0,-2.0,-2.0 L8.0,2.0 c-1.1,0.0,-2.0,0.9,-2.0,2.0 v12.0 c0.0,1.1,0.9,2.0,2.0,2.0 h12.0 c1.1,0.0,2.0,-0.9,2.0,-2.0 Z M11.4,12.53 l1.63,2.18 l2.58,-3.22 c0.2,-0.25,0.58,-0.25,0.78,0.0 l2.96,3.7 c0.26,0.33,0.03,0.81,-0.39,0.81 L9.0,16.0 c-0.41,0.0,-0.65,-0.47,-0.4,-0.8 l2.0,-2.67 c0.2,-0.26,0.6,-0.26,0.8,0.0 Z M2.0,7.0 v13.0 c0.0,1.1,0.9,2.0,2.0,2.0 h13.0 c0.55,0.0,1.0,-0.45,1.0,-1.0 s-0.45,-1.0,-1.0,-1.0 L5.0,20.0 c-0.55,0.0,-1.0,-0.45,-1.0,-1.0 L4.0,7.0 c0.0,-0.55,-0.45,-1.0,-1.0,-1.0 s-1.0,0.45,-1.0,1.0 Z"),
            fill = SolidColor(Color.Black),
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1.0f,
        )
    }.also { _photoLibrary = it }

private var _qrCode2: ImageVector? = null
val Icons.Rounded.QrCode2: ImageVector
    get() = _qrCode2 ?: materialIcon(name = "Rounded.QrCode2") {
        addPath(
            pathData = addPathNodes("M15.0,21.0 h-2.0 v-2.0 h2.0 V21.0 Z M13.0,14.0 h-2.0 v5.0 h2.0 V14.0 Z M21.0,12.0 h-2.0 v4.0 h2.0 V12.0 Z M19.0,10.0 h-2.0 v2.0 h2.0 V10.0 Z M7.0,12.0 H5.0 v2.0 h2.0 V12.0 Z M5.0,10.0 H3.0 v2.0 h2.0 V10.0 Z M12.0,5.0 h2.0 V3.0 h-2.0 V5.0 Z M4.5,4.5 v3.0 h3.0 v-3.0 H4.5 Z M8.0,9.0 H4.0 C3.45,9.0,3.0,8.55,3.0,8.0 V4.0 c0.0,-0.55,0.45,-1.0,1.0,-1.0 h4.0 c0.55,0.0,1.0,0.45,1.0,1.0 v4.0 C9.0,8.55,8.55,9.0,8.0,9.0 Z M4.5,16.5 v3.0 h3.0 v-3.0 H4.5 Z M8.0,21.0 H4.0 c-0.55,0.0,-1.0,-0.45,-1.0,-1.0 v-4.0 c0.0,-0.55,0.45,-1.0,1.0,-1.0 h4.0 c0.55,0.0,1.0,0.45,1.0,1.0 v4.0 C9.0,20.55,8.55,21.0,8.0,21.0 Z M16.5,4.5 v3.0 h3.0 v-3.0 H16.5 Z M20.0,9.0 h-4.0 c-0.55,0.0,-1.0,-0.45,-1.0,-1.0 V4.0 c0.0,-0.55,0.45,-1.0,1.0,-1.0 h4.0 c0.55,0.0,1.0,0.45,1.0,1.0 v4.0 C21.0,8.55,20.55,9.0,20.0,9.0 Z M19.0,19.0 v-3.0 l-4.0,0.0 v2.0 h2.0 v3.0 h4.0 v-2.0 H19.0 Z M17.0,12.0 l-4.0,0.0 v2.0 h4.0 V12.0 Z M13.0,10.0 H7.0 v2.0 h2.0 v2.0 h2.0 v-2.0 h2.0 V10.0 Z M14.0,9.0 V7.0 h-2.0 V5.0 h-2.0 v4.0 L14.0,9.0 Z M6.75,5.25 h-1.5 v1.5 h1.5 V5.25 Z M6.75,17.25 h-1.5 v1.5 h1.5 V17.25 Z M18.75,5.25 h-1.5 v1.5 h1.5 V5.25 Z"),
            fill = SolidColor(Color.Black),
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1.0f,
        )
    }.also { _qrCode2 = it }

private var _qrCodeScanner: ImageVector? = null
val Icons.Rounded.QrCodeScanner: ImageVector
    get() = _qrCodeScanner ?: materialIcon(name = "Rounded.QrCodeScanner") {
        addPath(
            pathData = addPathNodes("M9.5,6.5 v3.0 h-3.0 v-3.0 H9.5 M11.0,5.0 H5.0 v6.0 h6.0 V5.0 L11.0,5.0 Z M9.5,14.5 v3.0 h-3.0 v-3.0 H9.5 M11.0,13.0 H5.0 v6.0 h6.0 V13.0 L11.0,13.0 Z M17.5,6.5 v3.0 h-3.0 v-3.0 H17.5 M19.0,5.0 h-6.0 v6.0 h6.0 V5.0 L19.0,5.0 Z M13.0,13.0 h1.5 v1.5 H13.0 V13.0 Z M14.5,14.5 H16.0 V16.0 h-1.5 V14.5 Z M16.0,13.0 h1.5 v1.5 H16.0 V13.0 Z M13.0,16.0 h1.5 v1.5 H13.0 V16.0 Z M14.5,17.5 H16.0 V19.0 h-1.5 V17.5 Z M16.0,16.0 h1.5 v1.5 H16.0 V16.0 Z M17.5,14.5 H19.0 V16.0 h-1.5 V14.5 Z M17.5,17.5 H19.0 V19.0 h-1.5 V17.5 Z M21.0,7.0 L21.0,7.0 c-0.55,0.0,-1.0,-0.45,-1.0,-1.0 V4.0 h-2.0 c-0.55,0.0,-1.0,-0.45,-1.0,-1.0 v0.0 c0.0,-0.55,0.45,-1.0,1.0,-1.0 h3.0 c0.55,0.0,1.0,0.45,1.0,1.0 v3.0 C22.0,6.55,21.55,7.0,21.0,7.0 Z M22.0,21.0 v-3.0 c0.0,-0.55,-0.45,-1.0,-1.0,-1.0 h0.0 c-0.55,0.0,-1.0,0.45,-1.0,1.0 v2.0 h-2.0 c-0.55,0.0,-1.0,0.45,-1.0,1.0 v0.0 c0.0,0.55,0.45,1.0,1.0,1.0 h3.0 C21.55,22.0,22.0,21.55,22.0,21.0 Z M3.0,22.0 h3.0 c0.55,0.0,1.0,-0.45,1.0,-1.0 v0.0 c0.0,-0.55,-0.45,-1.0,-1.0,-1.0 H4.0 v-2.0 c0.0,-0.55,-0.45,-1.0,-1.0,-1.0 h0.0 c-0.55,0.0,-1.0,0.45,-1.0,1.0 v3.0 C2.0,21.55,2.45,22.0,3.0,22.0 Z M2.0,3.0 v3.0 c0.0,0.55,0.45,1.0,1.0,1.0 h0.0 c0.55,0.0,1.0,-0.45,1.0,-1.0 V4.0 h2.0 c0.55,0.0,1.0,-0.45,1.0,-1.0 v0.0 c0.0,-0.55,-0.45,-1.0,-1.0,-1.0 H3.0 C2.45,2.0,2.0,2.45,2.0,3.0 Z"),
            fill = SolidColor(Color.Black),
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1.0f,
        )
    }.also { _qrCodeScanner = it }

private var _repeat: ImageVector? = null
val Icons.Rounded.Repeat: ImageVector
    get() = _repeat ?: materialIcon(name = "Rounded.Repeat") {
        addPath(
            pathData = addPathNodes("M7.0,7.0 h10.0 v1.79 c0.0,0.45,0.54,0.67,0.85,0.35 l2.79,-2.79 c0.2,-0.2,0.2,-0.51,0.0,-0.71 l-2.79,-2.79 c-0.31,-0.31,-0.85,-0.09,-0.85,0.36 L17.0,5.0 L6.0,5.0 c-0.55,0.0,-1.0,0.45,-1.0,1.0 v4.0 c0.0,0.55,0.45,1.0,1.0,1.0 s1.0,-0.45,1.0,-1.0 L7.0,7.0 Z M17.0,17.0 L7.0,17.0 v-1.79 c0.0,-0.45,-0.54,-0.67,-0.85,-0.35 l-2.79,2.79 c-0.2,0.2,-0.2,0.51,0.0,0.71 l2.79,2.79 c0.31,0.31,0.85,0.09,0.85,-0.36 L7.0,19.0 h11.0 c0.55,0.0,1.0,-0.45,1.0,-1.0 v-4.0 c0.0,-0.55,-0.45,-1.0,-1.0,-1.0 s-1.0,0.45,-1.0,1.0 v3.0 Z"),
            fill = SolidColor(Color.Black),
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1.0f,
        )
    }.also { _repeat = it }

private var _repeatOne: ImageVector? = null
val Icons.Rounded.RepeatOne: ImageVector
    get() = _repeatOne ?: materialIcon(name = "Rounded.RepeatOne") {
        addPath(
            pathData = addPathNodes("M7.0,7.0 h10.0 v1.79 c0.0,0.45,0.54,0.67,0.85,0.35 l2.79,-2.79 c0.2,-0.2,0.2,-0.51,0.0,-0.71 l-2.79,-2.79 c-0.31,-0.31,-0.85,-0.09,-0.85,0.36 L17.0,5.0 L6.0,5.0 c-0.55,0.0,-1.0,0.45,-1.0,1.0 v4.0 c0.0,0.55,0.45,1.0,1.0,1.0 s1.0,-0.45,1.0,-1.0 L7.0,7.0 Z M17.0,17.0 L7.0,17.0 v-1.79 c0.0,-0.45,-0.54,-0.67,-0.85,-0.35 l-2.79,2.79 c-0.2,0.2,-0.2,0.51,0.0,0.71 l2.79,2.79 c0.31,0.31,0.85,0.09,0.85,-0.36 L7.0,19.0 h11.0 c0.55,0.0,1.0,-0.45,1.0,-1.0 v-4.0 c0.0,-0.55,-0.45,-1.0,-1.0,-1.0 s-1.0,0.45,-1.0,1.0 v3.0 Z M13.0,14.25 L13.0,9.81 c0.0,-0.45,-0.36,-0.81,-0.81,-0.81 c-0.13,0.0,-0.25,0.03,-0.36,0.09 l-1.49,0.74 c-0.21,0.1,-0.34,0.32,-0.34,0.55 c0.0,0.34,0.28,0.62,0.62,0.62 h0.88 v3.25 c0.0,0.41,0.34,0.75,0.75,0.75 s0.75,-0.34,0.75,-0.75 Z"),
            fill = SolidColor(Color.Black),
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1.0f,
        )
    }.also { _repeatOne = it }

private var _restartAlt: ImageVector? = null
val Icons.Rounded.RestartAlt: ImageVector
    get() = _restartAlt ?: materialIcon(name = "Rounded.RestartAlt") {
        addPath(
            pathData = addPathNodes("M12.0,5.0 V3.21 c0.0,-0.45,-0.54,-0.67,-0.85,-0.35 L8.35,5.65 c-0.2,0.2,-0.2,0.51,0.0,0.71 l2.79,2.79 C11.46,9.46,12.0,9.24,12.0,8.79 V7.0 c3.31,0.0,6.0,2.69,6.0,6.0 c0.0,2.72,-1.83,5.02,-4.31,5.75 C13.27,18.87,13.0,19.27,13.0,19.7 v0.0 c0.0,0.65,0.62,1.16,1.25,0.97 C17.57,19.7,20.0,16.64,20.0,13.0 C20.0,8.58,16.42,5.0,12.0,5.0 Z"),
            fill = SolidColor(Color.Black),
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1.0f,
        )
        addPath(
            pathData = addPathNodes("M6.0,13.0 c0.0,-1.34,0.44,-2.58,1.19,-3.59 c0.3,-0.4,0.26,-0.95,-0.09,-1.31 l0.0,0.0 C6.68,7.68,5.96,7.72,5.6,8.2 C4.6,9.54,4.0,11.2,4.0,13.0 c0.0,3.64,2.43,6.7,5.75,7.67 C10.38,20.86,11.0,20.35,11.0,19.7 v0.0 c0.0,-0.43,-0.27,-0.83,-0.69,-0.95 C7.83,18.02,6.0,15.72,6.0,13.0 Z"),
            fill = SolidColor(Color.Black),
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1.0f,
        )
    }.also { _restartAlt = it }

private var _schedule: ImageVector? = null
val Icons.Rounded.Schedule: ImageVector
    get() = _schedule ?: materialIcon(name = "Rounded.Schedule") {
        addPath(
            pathData = addPathNodes("M11.99,2.0 C6.47,2.0,2.0,6.48,2.0,12.0 s4.47,10.0,9.99,10.0 C17.52,22.0,22.0,17.52,22.0,12.0 S17.52,2.0,11.99,2.0 Z M12.0,20.0 c-4.42,0.0,-8.0,-3.58,-8.0,-8.0 s3.58,-8.0,8.0,-8.0 s8.0,3.58,8.0,8.0 s-3.58,8.0,-8.0,8.0 Z M11.78,7.0 h-0.06 c-0.4,0.0,-0.72,0.32,-0.72,0.72 v4.72 c0.0,0.35,0.18,0.68,0.49,0.86 l4.15,2.49 c0.34,0.2,0.78,0.1,0.98,-0.24 c0.21,-0.34,0.1,-0.79,-0.25,-0.99 l-3.87,-2.3 L12.5,7.72 c0.0,-0.4,-0.32,-0.72,-0.72,-0.72 Z"),
            fill = SolidColor(Color.Black),
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1.0f,
        )
    }.also { _schedule = it }

private var _shuffle: ImageVector? = null
val Icons.Rounded.Shuffle: ImageVector
    get() = _shuffle ?: materialIcon(name = "Rounded.Shuffle") {
        addPath(
            pathData = addPathNodes("M10.59,9.17 L6.12,4.7 c-0.39,-0.39,-1.02,-0.39,-1.41,0.0 c-0.39,0.39,-0.39,1.02,0.0,1.41 l4.46,4.46 l1.42,-1.4 Z M15.35,4.85 l1.19,1.19 L4.7,17.88 c-0.39,0.39,-0.39,1.02,0.0,1.41 c0.39,0.39,1.02,0.39,1.41,0.0 L17.96,7.46 l1.19,1.19 c0.31,0.31,0.85,0.09,0.85,-0.36 L20.0,4.5 c0.0,-0.28,-0.22,-0.5,-0.5,-0.5 h-3.79 c-0.45,0.0,-0.67,0.54,-0.36,0.85 Z M14.83,13.41 l-1.41,1.41 l3.13,3.13 l-1.2,1.2 c-0.31,0.31,-0.09,0.85,0.36,0.85 h3.79 c0.28,0.0,0.5,-0.22,0.5,-0.5 v-3.79 c0.0,-0.45,-0.54,-0.67,-0.85,-0.35 l-1.19,1.19 l-3.13,-3.14 Z"),
            fill = SolidColor(Color.Black),
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1.0f,
        )
    }.also { _shuffle = it }

private var _skipNext: ImageVector? = null
val Icons.Rounded.SkipNext: ImageVector
    get() = _skipNext ?: materialIcon(name = "Rounded.SkipNext") {
        addPath(
            pathData = addPathNodes("M7.58,16.89 l5.77,-4.07 c0.56,-0.4,0.56,-1.24,0.0,-1.63 L7.58,7.11 C6.91,6.65,6.0,7.12,6.0,7.93 v8.14 c0.0,0.81,0.91,1.28,1.58,0.82 Z M16.0,7.0 v10.0 c0.0,0.55,0.45,1.0,1.0,1.0 s1.0,-0.45,1.0,-1.0 V7.0 c0.0,-0.55,-0.45,-1.0,-1.0,-1.0 s-1.0,0.45,-1.0,1.0 Z"),
            fill = SolidColor(Color.Black),
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1.0f,
        )
    }.also { _skipNext = it }

private var _skipPrevious: ImageVector? = null
val Icons.Rounded.SkipPrevious: ImageVector
    get() = _skipPrevious ?: materialIcon(name = "Rounded.SkipPrevious") {
        addPath(
            pathData = addPathNodes("M7.0,6.0 c0.55,0.0,1.0,0.45,1.0,1.0 v10.0 c0.0,0.55,-0.45,1.0,-1.0,1.0 s-1.0,-0.45,-1.0,-1.0 L6.0,7.0 c0.0,-0.55,0.45,-1.0,1.0,-1.0 Z M10.66,12.82 l5.77,4.07 c0.66,0.47,1.58,-0.01,1.58,-0.82 L18.01,7.93 c0.0,-0.81,-0.91,-1.28,-1.58,-0.82 l-5.77,4.07 c-0.57,0.4,-0.57,1.24,0.0,1.64 Z"),
            fill = SolidColor(Color.Black),
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1.0f,
        )
    }.also { _skipPrevious = it }

private var _smartphone: ImageVector? = null
val Icons.Rounded.Smartphone: ImageVector
    get() = _smartphone ?: materialIcon(name = "Rounded.Smartphone") {
        addPath(
            pathData = addPathNodes("M17.0,1.01 L7.0,1.0 c-1.1,0.0,-2.0,0.9,-2.0,2.0 v18.0 c0.0,1.1,0.9,2.0,2.0,2.0 h10.0 c1.1,0.0,2.0,-0.9,2.0,-2.0 V3.0 c0.0,-1.1,-0.9,-1.99,-2.0,-1.99 Z M17.0,19.0 H7.0 V5.0 h10.0 v14.0 Z"),
            fill = SolidColor(Color.Black),
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1.0f,
        )
    }.also { _smartphone = it }

private var _swapHoriz: ImageVector? = null
val Icons.Rounded.SwapHoriz: ImageVector
    get() = _swapHoriz ?: materialIcon(name = "Rounded.SwapHoriz") {
        addPath(
            pathData = addPathNodes("M6.14,11.86 l-2.78,2.79 c-0.19,0.2,-0.19,0.51,0.0,0.71 l2.78,2.79 c0.31,0.32,0.85,0.09,0.85,-0.35 L6.99,16.0 L13.0,16.0 c0.55,0.0,1.0,-0.45,1.0,-1.0 s-0.45,-1.0,-1.0,-1.0 L6.99,14.0 v-1.79 c0.0,-0.45,-0.54,-0.67,-0.85,-0.35 Z M20.65,8.65 l-2.78,-2.79 c-0.31,-0.32,-0.85,-0.09,-0.85,0.35 L17.02,8.0 L11.0,8.0 c-0.55,0.0,-1.0,0.45,-1.0,1.0 s0.45,1.0,1.0,1.0 h6.01 v1.79 c0.0,0.45,0.54,0.67,0.85,0.35 l2.78,-2.79 c0.2,-0.19,0.2,-0.51,0.01,-0.7 Z"),
            fill = SolidColor(Color.Black),
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1.0f,
        )
    }.also { _swapHoriz = it }

private var _swapVert: ImageVector? = null
val Icons.Rounded.SwapVert: ImageVector
    get() = _swapVert ?: materialIcon(name = "Rounded.SwapVert") {
        addPath(
            pathData = addPathNodes("M16.0,17.01 V11.0 c0.0,-0.55,-0.45,-1.0,-1.0,-1.0 s-1.0,0.45,-1.0,1.0 v6.01 h-1.79 c-0.45,0.0,-0.67,0.54,-0.35,0.85 l2.79,2.78 c0.2,0.19,0.51,0.19,0.71,0.0 l2.79,-2.78 c0.32,-0.31,0.09,-0.85,-0.35,-0.85 H16.0 Z M8.65,3.35 L5.86,6.14 c-0.32,0.31,-0.1,0.85,0.35,0.85 H8.0 V13.0 c0.0,0.55,0.45,1.0,1.0,1.0 s1.0,-0.45,1.0,-1.0 V6.99 h1.79 c0.45,0.0,0.67,-0.54,0.35,-0.85 L9.35,3.35 c-0.19,-0.19,-0.51,-0.19,-0.7,0.0 Z"),
            fill = SolidColor(Color.Black),
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1.0f,
        )
    }.also { _swapVert = it }

private var _tune: ImageVector? = null
val Icons.Rounded.Tune: ImageVector
    get() = _tune ?: materialIcon(name = "Rounded.Tune") {
        addPath(
            pathData = addPathNodes("M3.0,18.0 c0.0,0.55,0.45,1.0,1.0,1.0 h5.0 v-2.0 L4.0,17.0 c-0.55,0.0,-1.0,0.45,-1.0,1.0 Z M3.0,6.0 c0.0,0.55,0.45,1.0,1.0,1.0 h9.0 L13.0,5.0 L4.0,5.0 c-0.55,0.0,-1.0,0.45,-1.0,1.0 Z M13.0,20.0 v-1.0 h7.0 c0.55,0.0,1.0,-0.45,1.0,-1.0 s-0.45,-1.0,-1.0,-1.0 h-7.0 v-1.0 c0.0,-0.55,-0.45,-1.0,-1.0,-1.0 s-1.0,0.45,-1.0,1.0 v4.0 c0.0,0.55,0.45,1.0,1.0,1.0 s1.0,-0.45,1.0,-1.0 Z M7.0,10.0 v1.0 L4.0,11.0 c-0.55,0.0,-1.0,0.45,-1.0,1.0 s0.45,1.0,1.0,1.0 h3.0 v1.0 c0.0,0.55,0.45,1.0,1.0,1.0 s1.0,-0.45,1.0,-1.0 v-4.0 c0.0,-0.55,-0.45,-1.0,-1.0,-1.0 s-1.0,0.45,-1.0,1.0 Z M21.0,12.0 c0.0,-0.55,-0.45,-1.0,-1.0,-1.0 h-9.0 v2.0 h9.0 c0.55,0.0,1.0,-0.45,1.0,-1.0 Z M16.0,9.0 c0.55,0.0,1.0,-0.45,1.0,-1.0 L17.0,7.0 h3.0 c0.55,0.0,1.0,-0.45,1.0,-1.0 s-0.45,-1.0,-1.0,-1.0 h-3.0 L17.0,4.0 c0.0,-0.55,-0.45,-1.0,-1.0,-1.0 s-1.0,0.45,-1.0,1.0 v4.0 c0.0,0.55,0.45,1.0,1.0,1.0 Z"),
            fill = SolidColor(Color.Black),
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1.0f,
        )
    }.also { _tune = it }

private var _chatBubbleOutline: ImageVector? = null
val Icons.Rounded.ChatBubbleOutline: ImageVector
    get() = _chatBubbleOutline ?: materialIcon(name = "Rounded.ChatBubbleOutline") {
        addPath(
            pathData = addPathNodes("M20.0,2.0 H4.0 c-1.1,0.0,-2.0,0.9,-2.0,2.0 v18.0 l4.0,-4.0 h14.0 c1.1,0.0,2.0,-0.9,2.0,-2.0 V4.0 c0.0,-1.1,-0.9,-2.0,-2.0,-2.0 Z M19.0,16.0 H6.0 l-2.0,2.0 V4.0 h16.0 v12.0 Z"),
            fill = SolidColor(Color.Black),
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1.0f,
        )
    }.also { _chatBubbleOutline = it }

private var _headphones: ImageVector? = null
val Icons.Rounded.Headphones: ImageVector
    get() = _headphones ?: materialIcon(name = "Rounded.Headphones") {
        addPath(
            pathData = addPathNodes("M12.0,3.0 c-4.97,0.0,-9.0,4.03,-9.0,9.0 v7.0 c0.0,1.1,0.9,2.0,2.0,2.0 h2.0 c1.1,0.0,2.0,-0.9,2.0,-2.0 v-4.0 c0.0,-1.1,-0.9,-2.0,-2.0,-2.0 H5.0 v-1.0 c0.0,-3.87,3.13,-7.0,7.0,-7.0 s7.0,3.13,7.0,7.0 v1.0 h-2.0 c-1.1,0.0,-2.0,0.9,-2.0,2.0 v4.0 c0.0,1.1,0.9,2.0,2.0,2.0 h2.0 c1.1,0.0,2.0,-0.9,2.0,-2.0 v-7.0 c0.0,-4.97,-4.03,-9.0,-9.0,-9.0 Z"),
            fill = SolidColor(Color.Black),
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1.0f,
        )
    }.also { _headphones = it }

private var _headsetOff: ImageVector? = null
val Icons.Rounded.HeadsetOff: ImageVector
    get() = _headsetOff ?: materialIcon(name = "Rounded.HeadsetOff") {
        addPath(
            pathData = addPathNodes("M12.0,4.0 c3.87,0.0,7.0,3.13,7.0,7.0 v1.0 h-2.0 c-0.8,0.0,-1.48,0.47,-1.81,1.15 l5.75,5.75 C20.98,18.77,21.0,18.64,21.0,18.5 V11.0 c0.0,-4.97,-4.03,-9.0,-9.0,-9.0 c-1.69,0.0,-3.27,0.47,-4.62,1.28 l1.48,1.48 C9.81,4.28,10.87,4.0,12.0,4.0 Z M2.81,2.81 c-0.39,-0.39,-1.02,-0.39,-1.41,0.0 c-0.39,0.39,-0.39,1.02,0.0,1.41 l2.02,2.02 C3.15,7.39,3.0,9.16,3.0,11.0 v7.0 c0.0,1.1,0.9,2.0,2.0,2.0 h2.0 c1.1,0.0,2.0,-0.9,2.0,-2.0 v-4.0 c0.0,-1.1,-0.9,-2.0,-2.0,-2.0 H5.0 v-1.0 c0.0,-1.28,0.35,-2.48,0.96,-3.51 l9.41,9.41 C15.14,17.22,15.0,17.6,15.0,18.0 v0.0 c0.0,0.49,0.18,0.93,0.47,1.28 l4.31,4.31 c0.39,0.39,1.02,0.39,1.41,0.0 c0.39,-0.39,0.39,-1.02,0.0,-1.41 L2.81,2.81 Z"),
            fill = SolidColor(Color.Black),
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1.0f,
        )
    }.also { _headsetOff = it }

private var _personAdd: ImageVector? = null
val Icons.Rounded.PersonAdd: ImageVector
    get() = _personAdd ?: materialIcon(name = "Rounded.PersonAdd") {
        addPath(
            pathData = addPathNodes("M15.0,12.0 c2.21,0.0,4.0,-1.79,4.0,-4.0 s-1.79,-4.0,-4.0,-4.0 s-4.0,1.79,-4.0,4.0 s1.79,4.0,4.0,4.0 Z M6.0,10.0 V8.0 c0.0,-0.55,-0.45,-1.0,-1.0,-1.0 s-1.0,0.45,-1.0,1.0 v2.0 H2.0 c-0.55,0.0,-1.0,0.45,-1.0,1.0 s0.45,1.0,1.0,1.0 h2.0 v2.0 c0.0,0.55,0.45,1.0,1.0,1.0 s1.0,-0.45,1.0,-1.0 v-2.0 h2.0 c0.55,0.0,1.0,-0.45,1.0,-1.0 s-0.45,-1.0,-1.0,-1.0 H6.0 Z M15.0,14.0 c-2.67,0.0,-8.0,1.34,-8.0,4.0 v1.0 c0.0,0.55,0.45,1.0,1.0,1.0 h14.0 c0.55,0.0,1.0,-0.45,1.0,-1.0 v-1.0 c0.0,-2.66,-5.33,-4.0,-8.0,-4.0 Z"),
            fill = SolidColor(Color.Black),
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1.0f,
        )
    }.also { _personAdd = it }

private var _reply: ImageVector? = null
val Icons.Rounded.Reply: ImageVector
    get() = _reply ?: materialIcon(name = "Rounded.Reply") {
        addPath(
            pathData = addPathNodes("M10.0,9.0 V7.41 c0.0,-0.89,-1.08,-1.34,-1.71,-0.71 L3.7,11.29 c-0.39,0.39,-0.39,1.02,0.0,1.41 l4.59,4.59 c0.63,0.63,1.71,0.19,1.71,-0.7 V14.9 c5.0,0.0,8.5,1.6,11.0,5.1 c-1.0,-5.0,-4.0,-10.0,-11.0,-11.0 Z"),
            fill = SolidColor(Color.Black),
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1.0f,
        )
    }.also { _reply = it }

