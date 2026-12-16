package com.cuscus.ffmpeggui.conversion

import com.cuscus.ffmpeggui.core.stack.HeldPart
import com.cuscus.ffmpeggui.core.stack.StackHop

/**
 * A change, an undo or a redo that was not made: it would have taken away or
 * changed [part], which an editor further up the map holds as a draft (see
 * core.stack.Drafts). [way] leads from the project to that editor, [title]
 * names it. Opening [part] in another kind of editor is refused the same way.
 */
data class HeldRefusal(
    val part: HeldPart,
    val way: List<StackHop>,
    val title: String,
)
