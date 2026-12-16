package com.example.escala5x2

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.FileProvider
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File
import java.io.FileOutputStream

val Context.dataStore by preferencesDataStore(name = "escala_5x2_prefs")

data class RegistroFuncionario(
    val nome: String,
    val trabalhaDomingo: Boolean
)

data class DadosSalvos(
    val funcionarios: List<RegistroFuncionario>,
    val ano: Int,
    val mes: Int,
    val semana: Int,
    val edicoesManuais: Map<String, StatusDia>,
    val feriadosCustom: Map<String, String>
)

class EscalaRepository(private val context: Context) {

    companion object {
        private val KEY_FUNCIONARIOS = stringPreferencesKey("funcionarios_v3")
        private val KEY_ANO = intPreferencesKey("ano_atual")
        private val KEY_MES = intPreferencesKey("mes_atual")
        private val KEY_SEMANA = intPreferencesKey("semana_atual")
        private val KEY_EDICOES = stringPreferencesKey("edicoes_manuais_v3")
        private val KEY_FERIADOS = stringPreferencesKey("feriados_custom_v1")

        private val LISTA_INICIAL = listOf(
            RegistroFuncionario("Carlos", true),
            RegistroFuncionario("Fernanda", true),
            RegistroFuncionario("Gabriel", true),
            RegistroFuncionario("Mariana", false),
            RegistroFuncionario("João", false),
            RegistroFuncionario("Lucas", false),
            RegistroFuncionario("Beatriz", false),
            RegistroFuncionario("Rafael", false)
        )
    }

    val dados: Flow<DadosSalvos> = context.dataStore.data.map { prefs ->
        val rawFuncs = prefs[KEY_FUNCIONARIOS]
        val listaFuncs = if (rawFuncs == null) {
            LISTA_INICIAL
        } else if (rawFuncs.isBlank()) {
            emptyList()
        } else {
            rawFuncs.split(";").mapNotNull { item ->
                val p = item.split("|")
                if (p.size == 2) RegistroFuncionario(p[0], p[1].toBoolean()) else null
            }
        }

        val ano = prefs[KEY_ANO] ?: 2026
        val mes = prefs[KEY_MES] ?: 12
        val semana = prefs[KEY_SEMANA] ?: 1

        val rawEdicoes = prefs[KEY_EDICOES] ?: ""
        val mapaEdicoes = mutableMapOf<String, StatusDia>()
        if (rawEdicoes.isNotBlank()) {
            rawEdicoes.split(";").forEach { entrada ->
                val partes = entrada.split("=")
                if (partes.size == 2) {
                    val status = StatusDia.entries.find { it.name == partes[1] }
                    if (status != null) mapaEdicoes[partes[0]] = status
                }
            }
        }

        val rawFeriados = prefs[KEY_FERIADOS] ?: ""
        val mapaFeriados = mutableMapOf<String, String>()
        if (rawFeriados.isNotBlank()) {
            rawFeriados.split(";").forEach { entrada ->
                val partes = entrada.split("=")
                if (partes.size == 2) mapaFeriados[partes[0]] = partes[1]
            }
        }

        DadosSalvos(listaFuncs, ano, mes, semana, mapaEdicoes, mapaFeriados)
    }

    suspend fun salvarFuncionarios(lista: List<RegistroFuncionario>) {
        context.dataStore.edit { prefs ->
            prefs[KEY_FUNCIONARIOS] = lista.joinToString(";") { "${it.nome}|${it.trabalhaDomingo}" }
        }
    }

    suspend fun salvarPeriodo(ano: Int, mes: Int, semana: Int) {
        context.dataStore.edit { prefs ->
            prefs[KEY_ANO] = ano
            prefs[KEY_MES] = mes
            prefs[KEY_SEMANA] = semana
        }
    }

    suspend fun salvarStatusDia(
        chaveCompleta: String,
        novoStatus: StatusDia?,
        mapaAtual: Map<String, StatusDia>
    ) {
        val novoMapa = mapaAtual.toMutableMap()
        if (novoStatus == null) {
            novoMapa.remove(chaveCompleta)
        } else {
            novoMapa[chaveCompleta] = novoStatus
        }
        context.dataStore.edit { prefs ->
            prefs[KEY_EDICOES] = novoMapa.entries.joinToString(";") { "${it.key}=${it.value.name}" }
        }
    }

    suspend fun definirNovaFolgaRotativa(
        prefixoSemanaNome: String,
        novoDiaFolga: DiaSemana,
        mapaAtual: Map<String, StatusDia>
    ) {
        val novoMapa = mapaAtual.toMutableMap()
        DiaSemana.entries.forEach { d ->
            if (d != DiaSemana.SABADO) {
                val chave = "$prefixoSemanaNome${d.name}"
                if (d == novoDiaFolga) {
                    novoMapa[chave] = StatusDia.FOLGA_ROTATIVA
                } else if (novoMapa[chave] == StatusDia.FOLGA_ROTATIVA || novoMapa[chave] == null) {
                    novoMapa[chave] = StatusDia.TRABALHO
                }
            }
        }
        context.dataStore.edit { prefs ->
            prefs[KEY_EDICOES] = novoMapa.entries.joinToString(";") { "${it.key}=${it.value.name}" }
        }
    }

    suspend fun salvarFeriadoCustom(dataIso: String, nomeFeriado: String, mapaAtual: Map<String, String>) {
        val novoMapa = mapaAtual.toMutableMap()
        novoMapa[dataIso] = nomeFeriado.trim().replace(";", "").replace("=", "")
        context.dataStore.edit { prefs ->
            prefs[KEY_FERIADOS] = novoMapa.entries.joinToString(";") { "${it.key}=${it.value}" }
        }
    }

    suspend fun removerFeriadoCustom(dataIso: String, mapaAtual: Map<String, String>) {
        val novoMapa = mapaAtual.toMutableMap()
        novoMapa.remove(dataIso)
        context.dataStore.edit { prefs ->
            prefs[KEY_FERIADOS] = novoMapa.entries.joinToString(";") { "${it.key}=${it.value}" }
        }
    }
}

object ExportadorEscala {
    fun compartilharTexto(
        context: Context,
        tituloMes: String,
        semana: Int,
        dias: List<DiaCalendario>,
        escala: List<FuncionarioEscala>
    ) {
        val periodo = "${dias.first().diaFormatado()}/${dias.first().data.monthValue} a ${dias.last().diaFormatado()}/${dias.last().data.monthValue}"
        val sb = StringBuilder()
        sb.appendLine("*ESCALA 5x2 — $tituloMes (Semana $semana)*")
        sb.appendLine("📅 Período: $periodo | Folga fixa: Sábado")

        val feriadosSemana = dias.filter { it.ehFeriado }
        if (feriadosSemana.isNotEmpty()) {
            val listaFer = feriadosSemana.joinToString(", ") { "${it.diaFormatado()}/${it.data.monthValue} (${it.nomeFeriado})" }
            sb.appendLine("🎉 Feriados na semana: $listaFer")
        }
        sb.appendLine()

        escala.forEach { func ->
            val detalhes = dias.filter { it.diaSemana != DiaSemana.SABADO }
                .mapNotNull { d ->
                    val st = func.statusNoDia(d.diaSemana)
                    if (st != StatusDia.TRABALHO) "${st.rotulo} (${d.diaSemana.nomeCurto} ${d.diaFormatado()})" else null
                }
            val resumo = if (detalhes.isEmpty()) "Sem folga extra" else detalhes.joinToString(", ")
            sb.appendLine("• *${func.nome}*: $resumo")
        }

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, sb.toString())
        }
        context.startActivity(Intent.createChooser(intent, "Enviar texto da escala..."))
    }

    fun compartilharImagemPNG(
        context: Context,
        tituloMes: String,
        semana: Int,
        dias: List<DiaCalendario>,
        escala: List<FuncionarioEscala>
    ) {
        val largura = 1080
        val alturaCabecalho = 200
        val alturaLinha = 68
        val alturaRodape = 95
        val alturaTotal = (alturaCabecalho + (escala.size * alturaLinha) + alturaRodape).coerceAtLeast(450)

        val bitmap = Bitmap.createBitmap(largura, alturaTotal, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(android.graphics.Color.WHITE)

        val paintTitulo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#1D1B20")
            textSize = 40f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val paintSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#555555")
            textSize = 25f
        }
        val paintTextoCol = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#222222")
            textSize = 25f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val paintNome = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#111111")
            textSize = 27f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val paintBadgeTexto = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 21f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val paintBox = Paint(Paint.ANTI_ALIAS_FLAG)

        canvas.drawText("Escala 5x2 — $tituloMes (Semana $semana)", 36f, 60f, paintTitulo)
        val periodo = "${dias.first().diaFormatado()}/${dias.first().data.monthValue} a ${dias.last().diaFormatado()}/${dias.last().data.monthValue}"
        canvas.drawText("Período: $periodo  •  Padrão: Sábado Folga Fixa", 36f, 98f, paintSub)

        val xInicioColunas = 270f
        val larguraColuna = 110f

        canvas.drawText("Funcionário", 36f, 165f, paintNome)
        dias.forEachIndexed { idx, diaCal ->
            val cx = xInicioColunas + (idx * larguraColuna) + (larguraColuna / 2f)
            if (diaCal.ehFeriado) {
                paintBox.color = android.graphics.Color.parseColor("#FFE0B2")
                val left = xInicioColunas + (idx * larguraColuna) + 6f
                canvas.drawRoundRect(RectF(left, 128f, left + larguraColuna - 12f, 178f), 8f, 8f, paintBox)
            }
            val rotuloCol = if (diaCal.ehFeriado) "★${diaCal.diaSemana.nomeCurto} ${diaCal.diaFormatado()}"
            else "${diaCal.diaSemana.nomeCurto} ${diaCal.diaFormatado()}"
            canvas.drawText(rotuloCol, cx, 165f, paintTextoCol)
        }

        var yAtual = alturaCabecalho.toFloat()
        escala.forEachIndexed { rowIdx, func ->
            if (rowIdx % 2 == 1) {
                paintBox.color = android.graphics.Color.parseColor("#F7F8FA")
                canvas.drawRect(24f, yAtual - 6f, largura - 24f, yAtual + alturaLinha - 10f, paintBox)
            }

            val prefixoNome = if (func.trabalhaDomingo) "★ ${func.nome}" else func.nome
            canvas.drawText(prefixoNome.take(14), 36f, yAtual + 36f, paintNome)

            dias.forEachIndexed { colIdx, diaCal ->
                val status = func.statusNoDia(diaCal.diaSemana)
                paintBox.color = when (status) {
                    StatusDia.TRABALHO -> android.graphics.Color.parseColor("#43A047")
                    StatusDia.FOLGA_ROTATIVA -> android.graphics.Color.parseColor("#1976D2")
                    StatusDia.FOLGA_FIXA -> android.graphics.Color.parseColor("#D32F2F")
                    StatusDia.FERIAS -> android.graphics.Color.parseColor("#F57C00")
                    StatusDia.ATESTADO -> android.graphics.Color.parseColor("#7B1FA2")
                }

                val left = xInicioColunas + (colIdx * larguraColuna) + 6f
                val rect = RectF(left, yAtual + 2f, left + larguraColuna - 12f, yAtual + 50f)
                canvas.drawRoundRect(rect, 10f, 10f, paintBox)
                canvas.drawText(status.rotulo, rect.centerX(), rect.centerY() + 8f, paintBadgeTexto)
            }

            yAtual += alturaLinha
        }

        paintBox.color = android.graphics.Color.parseColor("#EDE7F6")
        canvas.drawRoundRect(RectF(24f, yAtual + 8f, largura - 24f, yAtual + 72f), 12f, 12f, paintBox)
        canvas.drawText("Ativos (${escala.size})", 36f, yAtual + 49f, paintNome)

        dias.forEachIndexed { colIdx, diaCal ->
            val ativos = escala.count { it.estaTrabalhando(diaCal.diaSemana) }
            val cx = xInicioColunas + (colIdx * larguraColuna) + (larguraColuna / 2f)
            canvas.drawText("$ativos", cx, yAtual + 49f, paintTextoCol)
        }

        val pasta = File(context.cacheDir, "escalas").apply { mkdirs() }
        val arquivo = File(pasta, "escala_semana_${semana}_${System.currentTimeMillis()}.png")
        FileOutputStream(arquivo).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", arquivo)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Enviar imagem da escala..."))
    }
}