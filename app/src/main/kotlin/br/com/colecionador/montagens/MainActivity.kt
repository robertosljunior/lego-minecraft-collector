package br.com.colecionador.montagens

import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import br.com.colecionador.montagens.texto.PORTUGUES_DO_BRASIL
import br.com.colecionador.montagens.ui.AppMontagens

class MainActivity : ComponentActivity() {
    /** Todo o texto do aplicativo está em português, então o que o sistema lê em voz alta também precisa estar. */
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
        applyOverrideConfiguration(Configuration().apply { setLocale(PORTUGUES_DO_BRASIL) })
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { AppMontagens(dependencias) }
    }
}
