package br.com.colecionador.montagens.ui.icones

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Ícones próprios em traço, em uma grade de 24 dp. */
object Icones {
    val Montar = traco("Montar", "M3 14h18v6H3z M7 8h10v6H7z M10 8V5h4v3")
    val Colecao = traco("Colecao", "M4 9h16v11H4z M4 9l2-5h12l2 5 M10 13h4")
    val Pecas = traco("Pecas", "M3 10h18v9H3z M6 10V6h4v4 M14 10V6h4v4")

    val Favorito = traco("Favorito", ESTRELA)
    val FavoritoMarcado = traco("FavoritoMarcado", ESTRELA, preenchido = true)
    val Escudo = traco("Escudo", "M12 3l7 3v5c0 4.6-2.9 8.3-7 10c-4.1-1.7-7-5.4-7-10V6z")
    val Busca = traco("Busca", "M10.5 4a6.5 6.5 0 1 0 0 13a6.5 6.5 0 1 0 0-13z M15.5 15.5L20 20")
    val Adicionar = traco("Adicionar", "M12 5v14 M5 12h14")
    val Menos = traco("Menos", "M5 12h14")
    val Voltar = traco("Voltar", "M19 12H5 M11 6l-6 6l6 6", espelhar = true)
    val MaisOpcoes = traco("MaisOpcoes", "M12 5.5v.01 M12 12v.01 M12 18.5v.01", espessura = 3f)
    val Compartilhar = traco("Compartilhar", "M6 12v8h12v-8 M12 15V4 M8 8l4-4l4 4")
    val Conferir = traco("Conferir", "M5 12.5l4.5 4.5L19 7.5")
    val Desfazer = traco("Desfazer", "M8.5 6.5L4 11l4.5 4.5 M4.5 11h10a4.5 4.5 0 0 1 0 9H11")
    val Figura = traco("Figura", "M9 3.5h6v5.5H9z M7 11h10l1 6.5H6z M9 17.5V21 M15 17.5V21")
    val Filtro = traco("Filtro", "M4 6h16 M7 12h10 M10 18h4")
    val Fechar = traco("Fechar", "M6 6l12 12 M18 6L6 18")
    val Manual = traco("Manual", "M12 6c-2-1.5-4.5-2-8-2v14c3.5 0 6 .5 8 2c2-1.5 4.5-2 8-2V4c-3.5 0-6 .5-8 2z M12 6v14")
    val Aviso = traco("Aviso", "M12 4L2.8 20h18.4z M12 10v4.5 M12 17.2v.01")
    val Expandir = traco("Expandir", "M6 9l6 6l6-6")
    val Recolher = traco("Recolher", "M6 15l6-6l6 6")
    val Avancar = traco("Avancar", "M9 6l6 6l-6 6", espelhar = true)
    val Remover = traco("Remover", "M4 7h16 M9 7V4h6v3 M6 7l1 13h10l1-13")
    val Editar = traco("Editar", "M4 20l1-4L16 5l3 3L8 19z")
    val Local = traco("Local", "M12 21c4-4.5 6.5-7.7 6.5-11a6.5 6.5 0 0 0-13 0c0 3.3 2.5 6.5 6.5 11z M12 8a2 2 0 1 0 0 4a2 2 0 0 0 0-4z")
    val Importar = traco("Importar", "M12 4v10 M8 10.5l4 4l4-4 M5 16v4h14v-4")
    val Exemplo = traco("Exemplo", "M8 5l11 7l-11 7z")
    val Reiniciar = traco("Reiniciar", "M5 12a7 7 0 1 0 2.2-5.1 M7.5 3v4.2h4.2")

    val FormaBloco = Pecas
    val FormaPlaca = traco("FormaPlaca", "M3 12h18v5H3z M6 12V9h4v3 M14 12V9h4v3")
    val FormaLisa = traco("FormaLisa", "M3 10h18v5H3z")
    val FormaInclinada = traco("FormaInclinada", "M3 19V8h6l12 8v3z")
    val FormaRedonda = traco("FormaRedonda", "M12 4a8 8 0 1 0 0 16a8 8 0 0 0 0-16z M12 8.5a3.5 3.5 0 1 0 0 7a3.5 3.5 0 0 0 0-7z")
    val FormaTechnic = traco("FormaTechnic", "M7 8h10a4 4 0 0 1 0 8H7a4 4 0 0 1 0-8z M7 12v.01 M12 12v.01 M17 12v.01")
    val FormaPlanta = traco("FormaPlanta", "M12 20v-9 M12 14c-4 0-6-2-6-6c4 0 6 2 6 6z M12 11c0-4 2-6 6-6c0 4-2 6-6 6z")
    val FormaOutra = traco("FormaOutra", "M12 3l8 4.5v9L12 21l-8-4.5v-9z M12 12l8-4.5 M12 12v9 M12 12L4 7.5")
}

private const val ESTRELA = "M12 3.5l2.6 5.4l5.9.8l-4.3 4.1l1 5.9L12 16.9l-5.2 2.8l1-5.9L3.5 9.7l5.9-.8z"

private fun traco(
    nome: String,
    caminho: String,
    espessura: Float = 1.8f,
    preenchido: Boolean = false,
    espelhar: Boolean = false,
): ImageVector = ImageVector.Builder(
    name = nome,
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
    autoMirror = espelhar,
).addPath(
    pathData = addPathNodes(caminho),
    fill = if (preenchido) SolidColor(Color.Black) else null,
    stroke = SolidColor(Color.Black),
    strokeLineWidth = espessura,
    strokeLineCap = StrokeCap.Round,
    strokeLineJoin = StrokeJoin.Round,
).build()
