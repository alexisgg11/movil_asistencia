package com.example.movil_final

import android.os.Bundle
import androidx.activity.ComponentActivity
import com.example.movil_final.app.showAsistenciaApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showAsistenciaApp()
    }
}
