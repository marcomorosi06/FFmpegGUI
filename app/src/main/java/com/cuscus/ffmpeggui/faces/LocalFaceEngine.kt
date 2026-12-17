package com.cuscus.ffmpeggui.faces

import androidx.compose.runtime.staticCompositionLocalOf

/** The face finder of the photo editor (see [FaceEngine]); null where there is none (previews). */
val LocalFaceEngine = staticCompositionLocalOf<FaceEngine?> { null }
