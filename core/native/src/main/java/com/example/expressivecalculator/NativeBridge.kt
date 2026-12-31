package com.example.expressivecalculator

object NativeBridge {
    init {
        System.loadLibrary("calc")
    }

    external fun version(): String
    external fun checkGlsl(vertex: String, fragment: String): String
}