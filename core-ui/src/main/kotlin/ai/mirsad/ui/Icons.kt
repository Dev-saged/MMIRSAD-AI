package ai.mirsad.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** أيقونات مرسومة يدوياً على شبكة 24 بخط موحد 1.8؛ الاتجاهية منها تنعكس في RTL. */
object MirsadIcons {
 private fun icon(name: String, mirror: Boolean, vararg paths: String): ImageVector =
  ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f, autoMirror = mirror).apply {
   paths.forEach { p ->
    val filled = p.startsWith("F:")
    addPath(
     pathData = addPathNodes(p.removePrefix("F:")),
     fill = if (filled) SolidColor(Color.Black) else null,
     stroke = if (filled) null else SolidColor(Color.Black),
     strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
    )
   }
  }.build()

 val Mic: ImageVector by lazy { icon("Mic", false, "M12 3a3 3 0 0 1 3 3v6a3 3 0 0 1-6 0V6a3 3 0 0 1 3-3z", "M6 11a6 6 0 0 0 12 0", "M12 17v4", "M9 21h6") }
 val Stop: ImageVector by lazy { icon("Stop", false, "F:M9 6h6a3 3 0 0 1 3 3v6a3 3 0 0 1-3 3H9a3 3 0 0 1-3-3V9a3 3 0 0 1 3-3z") }
 val Home: ImageVector by lazy { icon("Home", false, "M4 11l8-7 8 7", "M6 10v10h12V10", "M10 20v-5h4v5") }
 val Tasks: ImageVector by lazy { icon("Tasks", false, "M10 6h10", "M10 12h10", "M10 18h10", "M4 6l1.2 1.2L7.5 5", "M4 12l1.2 1.2L7.5 11", "M4 18l1.2 1.2L7.5 17") }
 val Chip: ImageVector by lazy { icon("Chip", false, "M8 6h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2z", "M10 10h4v4h-4z", "M9 3v3", "M15 3v3", "M9 18v3", "M15 18v3", "M3 9h3", "M3 15h3", "M18 9h3", "M18 15h3") }
 val Memory: ImageVector by lazy { icon("Memory", false, "M6 4h10a2 2 0 0 1 2 2v14l-3-2-3 2-3-2-3 2V4z", "M9 9h6", "M9 13h4") }
 val Settings: ImageVector by lazy { icon("Settings", false, "M4 7h9", "M19 7h1", "M4 17h3", "M13 17h7", "M13.5 7a2.5 2.5 0 1 0 5.0 0a2.5 2.5 0 1 0 -5.0 0", "M7.5 17a2.5 2.5 0 1 0 5.0 0a2.5 2.5 0 1 0 -5.0 0") }
 val Shield: ImageVector by lazy { icon("Shield", false, "M12 3l7 3v5c0 4.5-3 8-7 10-4-2-7-5.5-7-10V6l7-3z", "M9 12l2 2 4-4") }
 val Screen: ImageVector by lazy { icon("Screen", false, "M4 8V5a1 1 0 0 1 1-1h3", "M16 4h3a1 1 0 0 1 1 1v3", "M20 16v3a1 1 0 0 1-1 1h-3", "M8 20H5a1 1 0 0 1-1-1v-3", "M9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0") }
 val Play: ImageVector by lazy { icon("Play", false, "F:M8 5.5v13l10-6.5z") }
 val Check: ImageVector by lazy { icon("Check", false, "M5 12.5l4.5 4.5L19 7.5") }
 val Close: ImageVector by lazy { icon("Close", false, "M6 6l12 12", "M18 6L6 18") }
 val Back: ImageVector by lazy { icon("Back", true, "M15 5l-7 7 7 7") }
 val Forward: ImageVector by lazy { icon("Forward", true, "M9 5l7 7-7 7") }
 val Plus: ImageVector by lazy { icon("Plus", false, "M12 5v14", "M5 12h14") }
 val Trash: ImageVector by lazy { icon("Trash", false, "M4 7h16", "M10 4h4", "M6 7l1 13h10l1-13", "M10 11v6", "M14 11v6") }
 val Edit: ImageVector by lazy { icon("Edit", false, "M4 20h4L19 9l-4-4L4 16v4z", "M13 7l4 4") }
 val Search: ImageVector by lazy { icon("Search", false, "M4.0 10.5a6.5 6.5 0 1 0 13.0 0a6.5 6.5 0 1 0 -13.0 0", "M15.5 15.5L20 20") }
 val Cloud: ImageVector by lazy { icon("Cloud", false, "M7 18h10a4 4 0 0 0 .5-8A6 6 0 0 0 6 9.5 4.3 4.3 0 0 0 7 18z") }
 val Phone: ImageVector by lazy { icon("Phone", false, "M8 3h8a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z", "M11 18h2") }
 val Key: ImageVector by lazy { icon("Key", false, "M4.5 12a3.5 3.5 0 1 0 7.0 0a3.5 3.5 0 1 0 -7.0 0", "M11.5 12H20", "M17 12v3", "M20 12v2") }
 val Download: ImageVector by lazy { icon("Download", false, "M12 4v11", "M7 10l5 5 5-5", "M5 20h14") }
 val Wave: ImageVector by lazy { icon("Wave", false, "M4 10v4", "M8 7v10", "M12 4v16", "M16 7v10", "M20 10v4") }
 val Bolt: ImageVector by lazy { icon("Bolt", false, "M13 3L5 13h6l-1 8 8-10h-6l1-8z") }
 val Info: ImageVector by lazy { icon("Info", false, "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0", "M12 11v6", "M12 7.5v.5") }
 val Lock: ImageVector by lazy { icon("Lock", false, "M7 11h10a2 2 0 0 1 2 2v6a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2v-6a2 2 0 0 1 2-2z", "M8.5 11V8a3.5 3.5 0 0 1 7 0v3") }
 val Globe: ImageVector by lazy { icon("Globe", false, "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0", "M3 12h18", "M12 3c2.8 3 2.8 15 0 18", "M12 3c-2.8 3-2.8 15 0 18") }
 val Sparkle: ImageVector by lazy { icon("Sparkle", false, "M12 3l1.8 5.2L19 10l-5.2 1.8L12 17l-1.8-5.2L5 10l5.2-1.8z", "M19 16l.7 2 2 .7-2 .7-.7 2-.7-2-2-.7 2-.7z") }
 val Clock: ImageVector by lazy { icon("Clock", false, "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0", "M12 7v5l3 2") }
 val Bell: ImageVector by lazy { icon("Bell", false, "M6 16.5V11a6 6 0 0 1 12 0v5.5l1.5 1.5h-15z", "M10 20.5a2.2 2.2 0 0 0 4 0", "M12 5V3.5") }
 val Plug: ImageVector by lazy { icon("Plug", false, "M9 3v5", "M15 3v5", "M6.5 8h11v3a5.5 5.5 0 0 1-11 0z", "M12 16.5V21") }
 val Pip: ImageVector by lazy { icon("Pip", false, "M5 5h14a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1z", "M12 12h6v5h-6z") }
 val History: ImageVector by lazy { icon("History", false, "M4 12a8 8 0 1 0 2.4-5.7", "M4 4v4h4", "M12 8v4l3 2") }
 val Speaker: ImageVector by lazy { icon("Speaker", false, "M5 9h3l5-4v14l-5-4H5z", "M16 9a4 4 0 0 1 0 6", "M18.5 6.5a7.5 7.5 0 0 1 0 11") }
 val Moon: ImageVector by lazy { icon("Moon", false, "M20 14.5A8 8 0 0 1 9.5 4a8 8 0 1 0 10.5 10.5z") }
 val Hand: ImageVector by lazy { icon("Hand", false, "M8 13V6a1.5 1.5 0 0 1 3 0v5", "M11 11V4.5a1.5 1.5 0 0 1 3 0V11", "M14 11V6a1.5 1.5 0 0 1 3 0v7c0 4-2.5 7-6 7-2.5 0-4-1.2-5.5-3.5L4 14a1.5 1.5 0 0 1 2.5-1.5L8 14") }
 val Refresh: ImageVector by lazy { icon("Refresh", false, "M20 12a8 8 0 1 1-2.4-5.7", "M20 4v4h-4") }
 val Talk: ImageVector by lazy { icon("Talk", false, "M6 5h12a2 2 0 0 1 2 2v7a2 2 0 0 1-2 2h-6l-4 4v-4H6a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2z", "M8.5 9h7", "M8.5 12h4") }
 val Power: ImageVector by lazy { icon("Power", false, "M12 3.5v8", "M7.2 6.6a7 7 0 1 0 9.6 0") }
 val Layers: ImageVector by lazy { icon("Layers", false, "M12 4l8 4-8 4-8-4z", "M4 12l8 4 8-4", "M4 16l8 4 8-4") }
}
