package p.q

import p.r.Missing
import java.io.File
import java.io.File

fun two(a: Int, b: Int): Int {
    val x = 1
    val x = 2
    return a + b + x
}

fun caller(): Int {
    val h = Helper()
    return two(1) + two(1, 2, 3) + helperFun(1, 2)
}

fun open(a: Int) {
    if (a > 0) {
        println(a)
