package p

import androidx.compose.runtime.Composable

@Composable
fun Title(text: String) { }

@Composable
internal fun Body(n: Int) { Title("x") }

fun plain(n: Int) { }
