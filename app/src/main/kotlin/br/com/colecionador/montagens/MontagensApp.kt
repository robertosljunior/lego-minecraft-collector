package br.com.colecionador.montagens

import android.app.Application
import android.content.Context

/** Guarda as dependências do processo. Um teste pode registrar uma subclasse que troque [dependencias]. */
open class MontagensApp : Application() {
    open val dependencias: Dependencias by lazy { Dependencias(this) }
}

/** Dependências do processo a partir de qualquer contexto, como `LocalContext.current.dependencias`. */
val Context.dependencias: Dependencias
    get() = (applicationContext as MontagensApp).dependencias
