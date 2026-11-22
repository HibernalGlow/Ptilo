package org.ptilo.core.inputbindings.editing

import org.ptilo.core.inputbindings.model.InputDescriptor
import org.ptilo.core.inputbindings.model.KeyTrigger
import org.ptilo.core.inputbindings.model.PointerAction
import org.ptilo.core.inputbindings.model.WheelDirection

/** Human-readable label for an input descriptor, used by the binding editor and conflict panel. */
fun InputDescriptor.displayLabel(areaLabel: (String) -> String = { it }): String = when (this) {
    is InputDescriptor.Keyboard -> listOfNotNull(
        if (ctrl) "Ctrl" else null,
        if (alt) "Alt" else null,
        if (shift) "Shift" else null,
        if (meta) "Meta" else null,
        if (trigger == KeyTrigger.Hold) "长按 $code" else code,
    ).joinToString(" + ")

    is InputDescriptor.Mouse -> listOfNotNull(
        "鼠标${button}键",
        when (action) {
            PointerAction.Click -> "单击"
            PointerAction.DoubleClick -> "双击"
            PointerAction.Press -> "按下"
            PointerAction.Hold -> "长按"
        },
        area?.let { "· ${areaLabel(it)}" },
    ).joinToString(" ")

    is InputDescriptor.MouseGesture ->
        "鼠标${button}键手势 ${directions.joinToString("-") { it.name.lowercase() }} (${trigger.name.lowercase()})"

    is InputDescriptor.Wheel -> listOfNotNull(
        if (ctrl) "Ctrl" else null,
        if (alt) "Alt" else null,
        if (shift) "Shift" else null,
        if (meta) "Meta" else null,
        "滚轮${if (direction == WheelDirection.Up) "上" else "下"}",
    ).joinToString(" + ")

    is InputDescriptor.Touch -> "触摸 ${gesture.name.lowercase()} · ${fingers} 指" +
        (area?.let { " · ${areaLabel(it)}" } ?: "")

    is InputDescriptor.Gamepad -> "手柄按钮 $button"
    is InputDescriptor.Radial -> "轮盘 $menuId · $itemId"
    is InputDescriptor.Command -> "命令 $command"
}
