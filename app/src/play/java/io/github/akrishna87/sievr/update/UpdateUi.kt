package io.github.akrishna87.sievr.update

import androidx.compose.runtime.Composable

// The GitHub APK shows its update controls in these places; the Play version shows nothing.

@Composable
fun UpdateBar() = Unit

@Composable
fun UpdateItem() = Unit

@Suppress("UNUSED_PARAMETER")
@Composable
fun UpdateSettings(on: Boolean, onChange: (Boolean) -> Unit) = Unit
