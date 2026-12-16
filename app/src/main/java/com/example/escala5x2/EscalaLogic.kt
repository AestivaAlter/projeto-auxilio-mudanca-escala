package com.example.escala5x2

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

enum class DiaSemana(val nomeCurto: String) {
    DOMINGO("Dom"),
    SEGUNDA("Seg"),
    TERCA("Ter"),
    QUARTA("Qua"),
    QUINTA("Qui"),
    SEXTA("Sex"),
    SABADO("Sáb")
}

enum class StatusDia(val rotulo: String) {
    TRABALHO("TRAB"),
    FOLGA_ROTATIVA("FOLGA"),
    FOLGA_FIXA("FIXA"),
    FERIAS("FÉRIAS"),
    ATESTADO("ATEST")
}

data class DiaCalendario(
    val diaSemana: DiaSemana,
    val data: LocalDate,
    val nomeFeriado: String? = null
) {
    fun diaFormatado(): String = String.format(Locale.ROOT, "%02d", data.dayOfMonth)
    val ehFeriado: Boolean get() = nomeFeriado != null
}

data class FuncionarioEscala(
    val nome: String,
    val trabalhaDomingo: Boolean,
    val overridesPorDia: Map<DiaSemana, StatusDia> = emptyMap()
) {
    fun statusNoDia(dia: DiaSemana): StatusDia {
        if (dia == DiaSemana.SABADO) return StatusDia.FOLGA_FIXA

        overridesPorDia[dia]?.let { return it }

        return if (trabalhaDomingo) {
            if (dia == DiaSemana.SEXTA) StatusDia.FOLGA_ROTATIVA else StatusDia.TRABALHO
        } else {
            if (dia == DiaSemana.DOMINGO) StatusDia.FOLGA_ROTATIVA else StatusDia.TRABALHO
        }
    }

    fun estaTrabalhando(dia: DiaSemana): Boolean = statusNoDia(dia) == StatusDia.TRABALHO
}

data class ResumoMensalFuncionario(
    val nome: String,
    val domingosTrabalhados: Int,
    val totalDiasTrabalhados: Int,
    val totalAusencias: Int
)

object FeriadosHelper {
    /**
     * Retorna o nome do feriado (nacional automático ou municipal/empresa cadastrado)
     * para a data informada, ou null se for dia comum.
     */
    fun obterFeriado(data: LocalDate, feriadosCustom: Map<String, String>): String? {
        // 1. Verifica feriados municipais/empresa cadastrados pelo usuário (chave yyyy-MM-dd)
        feriadosCustom[data.toString()]?.let { return it }

        // 2. Verifica feriados nacionais fixos do Brasil
        val chaveMesDia = String.format(Locale.ROOT, "%02d-%02d", data.monthValue, data.dayOfMonth)
        val fixo = when (chaveMesDia) {
            "01-01" -> "Confraternização Universal"
            "04-21" -> "Tiradentes"
            "05-01" -> "Dia do Trabalho"
            "09-07" -> "Independência do Brasil"
            "10-12" -> "Nossa Sra. Aparecida"
            "11-02" -> "Finados"
            "11-15" -> "Proclamação da República"
            "11-20" -> "Consciência Negra"
            "12-25" -> "Natal"
            else -> null
        }
        if (fixo != null) return fixo

        // 3. Verifica feriados nacionais móveis calculados a partir da Páscoa
        val pascoa = calcularPascoa(data.year)
        return when (data) {
            pascoa.minusDays(47) -> "Carnaval"
            pascoa.minusDays(2) -> "Sexta-feira Santa"
            pascoa.plusDays(60) -> "Corpus Christi"
            else -> null
        }
    }

    private fun calcularPascoa(ano: Int): LocalDate {
        val a = ano % 19
        val b = ano / 100
        val c = ano % 100
        val d = b / 4
        val e = b % 4
        val f = (b + 8) / 25
        val g = (b - f + 1) / 3
        val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4
        val k = c % 4
        val l = (32 + 2 * e + 2 * i - h - k) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val mes = (h + l - 7 * m + 114) / 31
        val dia = ((h + l - 7 * m + 114) % 31) + 1
        return LocalDate.of(ano, mes, dia)
    }
}

object CalendarioHelper {
    fun formatarMesAno(ano: Int, mes: Int): String {
        val ym = YearMonth.of(ano, mes)
        val nomeMes = ym.month.getDisplayName(TextStyle.FULL, Locale("pt", "BR"))
            .replaceFirstChar { it.uppercase() }
        return "$nomeMes$ano"
    }

    fun obterDiasDaSemana(
        ano: Int,
        mes: Int,
        semana: Int,
        feriadosCustom: Map<String, String> = emptyMap()
    ): List<DiaCalendario> {
        val primeiroDiaMes = LocalDate.of(ano, mes, 1)
        val domingoSemana1 = primeiroDiaMes.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY))
        val inicioSemana = domingoSemana1.plusWeeks((semana - 1).toLong())

        return DiaSemana.entries.mapIndexed { index, diaSemana ->
            val data = inicioSemana.plusDays(index.toLong())
            DiaCalendario(
                diaSemana = diaSemana,
                data = data,
                nomeFeriado = FeriadosHelper.obterFeriado(data, feriadosCustom)
            )
        }
    }
}

object GeradorRotacao {
    fun calcularEscalaDaSemana(
        funcionarios: List<RegistroFuncionario>,
        ano: Int,
        mes: Int,
        semana: Int,
        edicoesManuais: Map<String, StatusDia>
    ): List<FuncionarioEscala> {
        if (funcionarios.isEmpty()) return emptyList()

        val qtdDomingo = funcionarios.count { it.trabalhaDomingo }.coerceIn(0, funcionarios.size)
        val indicePeriodo = ((ano - 2026) * 48) + ((mes - 1) * 4) + (semana - 1)
        val deslocamento = if (qtdDomingo > 0) {
            Math.floorMod(indicePeriodo * qtdDomingo, funcionarios.size)
        } else {
            0
        }

        val indicesDomingo = (0 until qtdDomingo).map { i ->
            (deslocamento + i) % funcionarios.size
        }.toSet()

        return funcionarios.mapIndexed { index, reg ->
            val prefixo = "$ano-$mes-S$semana:${reg.nome}:"
            val overrides = mutableMapOf<DiaSemana, StatusDia>()

            edicoesManuais.forEach { (chave, status) ->
                if (chave.startsWith(prefixo)) {
                    val diaNome = chave.removePrefix(prefixo)
                    DiaSemana.entries.find { it.name == diaNome }?.let { dia ->
                        overrides[dia] = status
                    }
                }
            }

            val trabalhaDom = when {
                overrides[DiaSemana.SEXTA] == StatusDia.FOLGA_ROTATIVA -> true
                overrides[DiaSemana.DOMINGO] == StatusDia.FOLGA_ROTATIVA -> false
                else -> index in indicesDomingo
            }

            FuncionarioEscala(
                nome = reg.nome,
                trabalhaDomingo = trabalhaDom,
                overridesPorDia = overrides
            )
        }
    }

    fun gerarResumoMensal(
        funcionarios: List<RegistroFuncionario>,
        ano: Int,
        mes: Int,
        edicoesManuais: Map<String, StatusDia>
    ): List<ResumoMensalFuncionario> {
        val contadores = funcionarios.associate { it.nome to Triple(0, 0, 0) }.toMutableMap()

        for (semana in 1..5) {
            val dias = CalendarioHelper.obterDiasDaSemana(ano, mes, semana)
            if (semana == 5 && dias.none { it.data.monthValue == mes }) continue

            val escalaSemana = calcularEscalaDaSemana(funcionarios, ano, mes, semana, edicoesManuais)
            escalaSemana.forEach { func ->
                var (doms, trabs, aus) = contadores[func.nome] ?: Triple(0, 0, 0)
                dias.forEach { diaCal ->
                    if (diaCal.data.monthValue == mes) {
                        val st = func.statusNoDia(diaCal.diaSemana)
                        if (st == StatusDia.TRABALHO) {
                            trabs++
                            if (diaCal.diaSemana == DiaSemana.DOMINGO) doms++
                        } else if (st == StatusDia.FERIAS || st == StatusDia.ATESTADO) {
                            aus++
                        }
                    }
                }
                contadores[func.nome] = Triple(doms, trabs, aus)
            }
        }

        return funcionarios.map { reg ->
            val (doms, trabs, aus) = contadores[reg.nome] ?: Triple(0, 0, 0)
            ResumoMensalFuncionario(reg.nome, doms, trabs, aus)
        }
    }
}