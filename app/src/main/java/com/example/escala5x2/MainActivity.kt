package com.example.escala5x2

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.escala5x2.ui.theme.Escala5x2Theme
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            Escala5x2Theme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color(0xFFF8F9FA)
                ) {
                    TelaPrincipalEscala()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaPrincipalEscala() {
    val context = LocalContext.current
    val repo = remember { EscalaRepository(context) }
    val scope = rememberCoroutineScope()

    val dados by repo.dados.collectAsState(
        initial = DadosSalvos(emptyList(), 2026, 12, 1, emptyMap(), emptyMap())
    )

    var novoNome by remember { mutableStateOf("") }
    var novoTrabalhaDomingo by remember { mutableStateOf(false) }

    // Estados dos diálogos
    var mostrarResumoMensal by remember { mutableStateOf(false) }
    var mostrarOpcoesCompartilhar by remember { mutableStateOf(false) }
    var mostrarDialogoFeriados by remember { mutableStateOf(false) }
    var funcionarioParaExcluir by remember { mutableStateOf<String?>(null) }
    var alvoAusencia by remember { mutableStateOf<Pair<String, DiaCalendario>?>(null) }

    val tituloMes = remember(dados.ano, dados.mes) {
        CalendarioHelper.formatarMesAno(dados.ano, dados.mes)
    }

    val diasDaSemana = remember(dados.ano, dados.mes, dados.semana, dados.feriadosCustom) {
        CalendarioHelper.obterDiasDaSemana(dados.ano, dados.mes, dados.semana, dados.feriadosCustom)
    }

    val escalaCompleta = remember(dados) {
        GeradorRotacao.calcularEscalaDaSemana(
            funcionarios = dados.funcionarios,
            ano = dados.ano,
            mes = dados.mes,
            semana = dados.semana,
            edicoesManuais = dados.edicoesManuais
        )
    }

    val grupoDestaque = escalaCompleta.filter { it.trabalhaDomingo }
    val grupoOutros = escalaCompleta.filter { !it.trabalhaDomingo }

    // Verifica se algum feriado cai em dia com equipe escalada (Dom a Sex)
    val feriadosNaSemana = diasDaSemana.filter { it.ehFeriado }

    // Estado único de rolagem horizontal compartilhado entre todas as linhas (mantém nomes fixos à esquerda)
    val scrollHorizontalDias = rememberScrollState()

    fun moverFuncionario(nome: String, direcao: Int) {
        val lista = dados.funcionarios.toMutableList()
        val idxAtual = lista.indexOfFirst { it.nome == nome }
        val novoIdx = idxAtual + direcao
        if (idxAtual in lista.indices && novoIdx in lista.indices) {
            val item = lista.removeAt(idxAtual)
            lista.add(novoIdx, item)
            scope.launch { repo.salvarFuncionarios(lista) }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Escala 5x2 — $tituloMes",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFFDCE6F1),
                    titleContentColor = Color(0xFF1D1B20)
                ),
                actions = {
                    IconButton(onClick = { mostrarDialogoFeriados = true }) {
                        Icon(Icons.Default.Event, contentDescription = "Feriados")
                    }
                    IconButton(
                        onClick = { mostrarResumoMensal = true },
                        enabled = escalaCompleta.isNotEmpty()
                    ) {
                        Icon(Icons.Default.BarChart, contentDescription = "Visão Mensal")
                    }
                    IconButton(
                        onClick = { mostrarOpcoesCompartilhar = true },
                        enabled = escalaCompleta.isNotEmpty()
                    ) {
                        Icon(Icons.Default.Share, contentDescription = "Compartilhar")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(12.dp)
        ) {
            // 1. Seletores de Mês e Semana
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SeletorPill(
                    texto = tituloMes,
                    modifier = Modifier.weight(1.2f),
                    onAnterior = {
                        val novoMes = if (dados.mes == 1) 12 else dados.mes - 1
                        val novoAno = if (dados.mes == 1) dados.ano - 1 else dados.ano
                        scope.launch { repo.salvarPeriodo(novoAno, novoMes, 1) }
                    },
                    onProximo = {
                        val novoMes = if (dados.mes == 12) 1 else dados.mes + 1
                        val novoAno = if (dados.mes == 12) dados.ano + 1 else dados.ano
                        scope.launch { repo.salvarPeriodo(novoAno, novoMes, 1) }
                    }
                )

                SeletorPill(
                    texto = "Semana ${dados.semana}",
                    modifier = Modifier.weight(1f),
                    onAnterior = {
                        if (dados.semana > 1) {
                            scope.launch { repo.salvarPeriodo(dados.ano, dados.mes, dados.semana - 1) }
                        }
                    },
                    onProximo = {
                        if (dados.semana < 5) {
                            scope.launch { repo.salvarPeriodo(dados.ano, dados.mes, dados.semana + 1) }
                        }
                    }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // 2. Adicionar Funcionário
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = novoNome,
                    onValueChange = { novoNome = it },
                    label = { Text("Nome do funcionário") },
                    placeholder = { Text("Ex: Marcelo") },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = {
                        val limpo = novoNome.trim().replace("|", "").replace(";", "").replace(":", "")
                        if (limpo.isNotBlank() && dados.funcionarios.none { it.nome.equals(limpo, true) }) {
                            val atualizada = dados.funcionarios + RegistroFuncionario(limpo, novoTrabalhaDomingo)
                            novoNome = ""
                            scope.launch { repo.salvarFuncionarios(atualizada) }
                        }
                    },
                    modifier = Modifier.height(54.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1B3A5C))
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Adicionar")
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { novoTrabalhaDomingo = !novoTrabalhaDomingo }
                    .padding(vertical = 2.dp)
            ) {
                Checkbox(
                    checked = novoTrabalhaDomingo,
                    onCheckedChange = { novoTrabalhaDomingo = it }
                )
                Text(
                    text = "Adicionar +1 vaga no rodízio de Domingo",
                    fontSize = 13.sp,
                    color = Color(0xFF333333)
                )
            }

            // Alerta visual caso exista feriado na semana atual
            if (feriadosNaSemana.isNotEmpty()) {
                val textoFeriados = feriadosNaSemana.joinToString(" • ") {
                    "${it.diaSemana.nomeCurto} ${it.diaFormatado()}: ${it.nomeFeriado}"
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFFFFF3E0))
                        .border(1.dp, Color(0xFFFFB74D), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = Color(0xFFE65100),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Feriado na semana: $textoFeriados",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFBF360C)
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            // 3. Grade da Escala com Coluna de Nomes Fixa à Esquerda
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (grupoDestaque.isNotEmpty()) {
                    item {
                        BannerSecao(
                            texto = "★ DESTAQUE: TRABALHAM DOMINGO • FOLGA SEXTA",
                            corFundo = Color(0xFFFFF8E1),
                            corTexto = Color(0xFF8D6E00)
                        )
                        CabecalhoDiasComData(dias = diasDaSemana, scrollState = scrollHorizontalDias)
                    }
                    items(grupoDestaque, key = { "dest_${it.nome}" }) { func ->
                        val indexGeral = dados.funcionarios.indexOfFirst { it.nome == func.nome }
                        LinhaFuncionarioCardFixa(
                            funcionario = func,
                            dias = diasDaSemana,
                            destaque = true,
                            scrollState = scrollHorizontalDias,
                            podeSubir = indexGeral > 0,
                            podeDescer = indexGeral in 0 until (dados.funcionarios.size - 1),
                            onSubir = { moverFuncionario(func.nome, -1) },
                            onDescer = { moverFuncionario(func.nome, 1) },
                            onToqueRapidoDia = { dia ->
                                if (dia != DiaSemana.SABADO) {
                                    val prefixo = "${dados.ano}-${dados.mes}-S${dados.semana}:${func.nome}:"
                                    scope.launch { repo.definirNovaFolgaRotativa(prefixo, dia, dados.edicoesManuais) }
                                }
                            },
                            onToqueLongoDia = { diaCal ->
                                if (diaCal.diaSemana != DiaSemana.SABADO) {
                                    alvoAusencia = func.nome to diaCal
                                }
                            },
                            onAlternarGrupo = {
                                val prefixo = "${dados.ano}-${dados.mes}-S${dados.semana}:${func.nome}:"
                                scope.launch { repo.definirNovaFolgaRotativa(prefixo, DiaSemana.DOMINGO, dados.edicoesManuais) }
                            },
                            onSolicitarExclusao = { funcionarioParaExcluir = func.nome }
                        )
                    }
                }

                if (grupoOutros.isNotEmpty()) {
                    item {
                        Spacer(modifier = Modifier.height(6.dp))
                        BannerSecao(
                            texto = "OUTROS FUNCIONÁRIOS (Seg a Sex • Folga Sáb e Dom)",
                            corFundo = Color(0xFFECEFF1),
                            corTexto = Color(0xFF37474F)
                        )
                        if (grupoDestaque.isEmpty()) {
                            CabecalhoDiasComData(dias = diasDaSemana, scrollState = scrollHorizontalDias)
                        }
                    }
                    items(grupoOutros, key = { "out_${it.nome}" }) { func ->
                        val indexGeral = dados.funcionarios.indexOfFirst { it.nome == func.nome }
                        LinhaFuncionarioCardFixa(
                            funcionario = func,
                            dias = diasDaSemana,
                            destaque = false,
                            scrollState = scrollHorizontalDias,
                            podeSubir = indexGeral > 0,
                            podeDescer = indexGeral in 0 until (dados.funcionarios.size - 1),
                            onSubir = { moverFuncionario(func.nome, -1) },
                            onDescer = { moverFuncionario(func.nome, 1) },
                            onToqueRapidoDia = { dia ->
                                if (dia != DiaSemana.SABADO) {
                                    val prefixo = "${dados.ano}-${dados.mes}-S${dados.semana}:${func.nome}:"
                                    scope.launch { repo.definirNovaFolgaRotativa(prefixo, dia, dados.edicoesManuais) }
                                }
                            },
                            onToqueLongoDia = { diaCal ->
                                if (diaCal.diaSemana != DiaSemana.SABADO) {
                                    alvoAusencia = func.nome to diaCal
                                }
                            },
                            onAlternarGrupo = {
                                val prefixo = "${dados.ano}-${dados.mes}-S${dados.semana}:${func.nome}:"
                                scope.launch { repo.definirNovaFolgaRotativa(prefixo, DiaSemana.SEXTA, dados.edicoesManuais) }
                            },
                            onSolicitarExclusao = { funcionarioParaExcluir = func.nome }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            RodapeAtivosFixo(
                escala = escalaCompleta,
                dias = diasDaSemana,
                scrollState = scrollHorizontalDias
            )
        }
    }

    // Diálogo de Confirmação ao Excluir Funcionário
    funcionarioParaExcluir?.let { nomeAlvo ->
        AlertDialog(
            onDismissRequest = { funcionarioParaExcluir = null },
            title = { Text("Excluir funcionário") },
            text = { Text("Deseja realmente excluir $nomeAlvo da escala?") },
            confirmButton = {
                Button(
                    onClick = {
                        val atualizada = dados.funcionarios.filterNot { it.nome == nomeAlvo }
                        scope.launch { repo.salvarFuncionarios(atualizada) }
                        funcionarioParaExcluir = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F))
                ) {
                    Text("Excluir")
                }
            },
            dismissButton = {
                TextButton(onClick = { funcionarioParaExcluir = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    // Diálogo para Cadastrar / Remover Feriados Municipais ou Folgas da Empresa
    if (mostrarDialogoFeriados) {
        var dataSelecionadaIso by remember { mutableStateOf(diasDaSemana.first().data.toString()) }
        var nomeNovoFeriado by remember { mutableStateOf("") }
        val fmtBr = DateTimeFormatter.ofPattern("dd/MM/yyyy")

        AlertDialog(
            onDismissRequest = { mostrarDialogoFeriados = false },
            title = { Text("Feriados Municipais / Empresa") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Selecione um dia desta semana para marcar como feriado ou folga da empresa:",
                        fontSize = 12.sp
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        diasDaSemana.forEach { d ->
                            val selecionado = dataSelecionadaIso == d.data.toString()
                            FilterChip(
                                selected = selecionado,
                                onClick = { dataSelecionadaIso = d.data.toString() },
                                label = { Text("${d.diaSemana.nomeCurto} ${d.diaFormatado()}") }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = nomeNovoFeriado,
                        onValueChange = { nomeNovoFeriado = it },
                        label = { Text("Descrição (ex: Aniversário da Cidade)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            if (nomeNovoFeriado.isNotBlank()) {
                                scope.launch {
                                    repo.salvarFeriadoCustom(dataSelecionadaIso, nomeNovoFeriado, dados.feriadosCustom)
                                    nomeNovoFeriado = ""
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Salvar Feriado")
                    }

                    if (dados.feriadosCustom.isNotEmpty()) {
                        HorizontalDivider()
                        Text("Feriados cadastrados:", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        LazyColumn(modifier = Modifier.heightIn(max = 140.dp)) {
                            items(dados.feriadosCustom.toList()) { (iso, desc) ->
                                val dataFormatada = runCatching { LocalDate.parse(iso).format(fmtBr) }.getOrDefault(iso)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("$dataFormatada — $desc", fontSize = 12.sp, modifier = Modifier.weight(1f))
                                    IconButton(
                                        onClick = {
                                            scope.launch { repo.removerFeriadoCustom(iso, dados.feriadosCustom) }
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = "Remover feriado", tint = Color.Red, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { mostrarDialogoFeriados = false }) {
                    Text("Fechar")
                }
            }
        )
    }

    // Diálogo de Férias / Atestado
    alvoAusencia?.let { (nomeFunc, diaCal) ->
        val chave = "${dados.ano}-${dados.mes}-S${dados.semana}:$nomeFunc:${diaCal.diaSemana.name}"
        AlertDialog(
            onDismissRequest = { alvoAusencia = null },
            title = { Text("$nomeFunc — ${diaCal.diaSemana.nomeCurto} ${diaCal.diaFormatado()}") },
            text = { Text("Escolha uma ocorrência para este dia (será descontada da contagem de Ativos):") },
            confirmButton = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = {
                            scope.launch { repo.salvarStatusDia(chave, StatusDia.FERIAS, dados.edicoesManuais) }
                            alvoAusencia = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF57C00))
                    ) {
                        Text("Marcar FÉRIAS")
                    }
                    Button(
                        onClick = {
                            scope.launch { repo.salvarStatusDia(chave, StatusDia.ATESTADO, dados.edicoesManuais) }
                            alvoAusencia = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7B1FA2))
                    ) {
                        Text("Marcar ATESTADO")
                    }
                    OutlinedButton(
                        onClick = {
                            scope.launch { repo.salvarStatusDia(chave, null, dados.edicoesManuais) }
                            alvoAusencia = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Restaurar Padrão da Escala")
                    }
                }
            }
        )
    }

    // Diálogo de Compartilhamento
    if (mostrarOpcoesCompartilhar) {
        AlertDialog(
            onDismissRequest = { mostrarOpcoesCompartilhar = false },
            title = { Text("Compartilhar Escala") },
            text = { Text("Como você deseja enviar a Semana ${dados.semana} ($tituloMes) no WhatsApp?") },
            confirmButton = {
                Button(
                    onClick = {
                        mostrarOpcoesCompartilhar = false
                        ExportadorEscala.compartilharImagemPNG(
                            context, tituloMes, dados.semana, diasDaSemana, escalaCompleta
                        )
                    }
                ) {
                    Text("Imagem da Tabela (PNG)")
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = {
                        mostrarOpcoesCompartilhar = false
                        ExportadorEscala.compartilharTexto(
                            context, tituloMes, dados.semana, diasDaSemana, escalaCompleta
                        )
                    }
                ) {
                    Text("Texto Formatado")
                }
            }
        )
    }

    // Visão Mensal Consolidada
    if (mostrarResumoMensal) {
        val resumoMensal = remember(dados) {
            GeradorRotacao.gerarResumoMensal(dados.funcionarios, dados.ano, dados.mes, dados.edicoesManuais)
        }
        AlertDialog(
            onDismissRequest = { mostrarResumoMensal = false },
            title = { Text("Consolidado — $tituloMes") },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFFDCE6F1))
                            .padding(6.dp)
                    ) {
                        Text("Nome", modifier = Modifier.weight(1.4f), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        Text("Domingos", modifier = Modifier.weight(0.9f), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        Text("Dias Trab.", modifier = Modifier.weight(0.9f), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        Text("Ausên.", modifier = Modifier.weight(0.8f), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                        items(resumoMensal) { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(item.nome, modifier = Modifier.weight(1.4f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                Text(
                                    text = "${item.domingosTrabalhados}",
                                    modifier = Modifier.weight(0.9f),
                                    textAlign = TextAlign.Center,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF1976D2),
                                    fontSize = 13.sp
                                )
                                Text("${item.totalDiasTrabalhados}", modifier = Modifier.weight(0.9f), textAlign = TextAlign.Center, fontSize = 13.sp)
                                Text("${item.totalAusencias}", modifier = Modifier.weight(0.8f), textAlign = TextAlign.Center, fontSize = 13.sp, color = Color(0xFFD32F2F))
                            }
                            HorizontalDivider(color = Color(0xFFEEEEEE))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { mostrarResumoMensal = false }) {
                    Text("Fechar")
                }
            }
        )
    }
}

@Composable
fun SeletorPill(
    texto: String,
    modifier: Modifier = Modifier,
    onAnterior: () -> Unit,
    onProximo: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Color.White)
            .border(1.dp, Color(0xFFD0D5DD), RoundedCornerShape(20.dp))
            .padding(horizontal = 4.dp, vertical = 2.dp)
    ) {
        IconButton(onClick = onAnterior, modifier = Modifier.size(30.dp)) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Anterior")
        }
        Text(text = texto, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        IconButton(onClick = onProximo, modifier = Modifier.size(30.dp)) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Próximo")
        }
    }
}

@Composable
fun BannerSecao(texto: String, corFundo: Color, corTexto: Color) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(corFundo)
            .padding(horizontal = 8.dp, vertical = 5.dp)
    ) {
        Text(
            text = texto,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = corTexto
        )
    }
}

@Composable
fun CabecalhoDiasComData(dias: List<DiaCalendario>, scrollState: ScrollState) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Coluna esquerda fixa
        Text(
            text = "Funcionário",
            modifier = Modifier
                .width(136.dp)
                .padding(start = 4.dp),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )

        // Colunas dos dias sincronizadas na rolagem horizontal
        Row(modifier = Modifier.horizontalScroll(scrollState)) {
            dias.forEach { diaCal ->
                Column(
                    modifier = Modifier
                        .width(48.dp)
                        .padding(horizontal = 1.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (diaCal.ehFeriado) Color(0xFFFFE0B2) else Color.Transparent)
                        .padding(vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (diaCal.ehFeriado) "★${diaCal.diaSemana.nomeCurto}" else diaCal.diaSemana.nomeCurto,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (diaCal.ehFeriado) Color(0xFFE65100) else Color.Unspecified
                    )
                    Text(
                        text = diaCal.diaFormatado(),
                        fontSize = 10.sp,
                        color = if (diaCal.ehFeriado) Color(0xFFE65100) else Color(0xFF555555)
                    )
                }
            }
            Spacer(modifier = Modifier.width(36.dp))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LinhaFuncionarioCardFixa(
    funcionario: FuncionarioEscala,
    dias: List<DiaCalendario>,
    destaque: Boolean,
    scrollState: ScrollState,
    podeSubir: Boolean,
    podeDescer: Boolean,
    onSubir: () -> Unit,
    onDescer: () -> Unit,
    onToqueRapidoDia: (DiaSemana) -> Unit,
    onToqueLongoDia: (DiaCalendario) -> Unit,
    onAlternarGrupo: () -> Unit,
    onSolicitarExclusao: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (destaque) Color(0xFFFFFDF5) else Color.White)
            .border(
                width = 1.dp,
                color = if (destaque) Color(0xFFFFD54F) else Color(0xFFE0E0E0),
                shape = RoundedCornerShape(8.dp)
            )
            .padding(vertical = 4.dp, horizontal = 4.dp)
    ) {
        // BLOCO FIXO À ESQUERDA: Estrela + Nome + Botões de Reordenar
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.width(132.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Star,
                contentDescription = "Alternar escala de domingo",
                tint = if (destaque) Color(0xFFFBC02D) else Color(0xFFBDBDBD),
                modifier = Modifier
                    .size(16.dp)
                    .clickable { onAlternarGrupo() }
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = funcionario.nome,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .clickable { onAlternarGrupo() }
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = Icons.Default.KeyboardArrowUp,
                    contentDescription = "Subir",
                    tint = if (podeSubir) Color(0xFF555555) else Color(0xFFDDDDDD),
                    modifier = Modifier
                        .size(16.dp)
                        .clickable(enabled = podeSubir) { onSubir() }
                )
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = "Descer",
                    tint = if (podeDescer) Color(0xFF555555) else Color(0xFFDDDDDD),
                    modifier = Modifier
                        .size(16.dp)
                        .clickable(enabled = podeDescer) { onDescer() }
                )
            }
        }

        // BLOCO ROLÁVEL À DIREITA: Dias da Semana + Botão Excluir
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.horizontalScroll(scrollState)
        ) {
            dias.forEach { diaCal ->
                val status = funcionario.statusNoDia(diaCal.diaSemana)
                val corFundo = when (status) {
                    StatusDia.FOLGA_FIXA -> Color(0xFFD32F2F)
                    StatusDia.FOLGA_ROTATIVA -> Color(0xFF1976D2)
                    StatusDia.TRABALHO -> Color(0xFF43A047)
                    StatusDia.FERIAS -> Color(0xFFF57C00)
                    StatusDia.ATESTADO -> Color(0xFF7B1FA2)
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .width(46.dp)
                        .height(32.dp)
                        .padding(horizontal = 2.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(corFundo)
                        .combinedClickable(
                            enabled = status != StatusDia.FOLGA_FIXA,
                            onClick = { onToqueRapidoDia(diaCal.diaSemana) },
                            onLongClick = { onToqueLongoDia(diaCal) }
                        )
                ) {
                    Text(
                        text = status.rotulo,
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            IconButton(onClick = onSolicitarExclusao, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Remover",
                    tint = Color(0xFFD32F2F),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun RodapeAtivosFixo(
    escala: List<FuncionarioEscala>,
    dias: List<DiaCalendario>,
    scrollState: ScrollState
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFFDCE6F1))
            .padding(vertical = 6.dp, horizontal = 4.dp)
    ) {
        Text(
            text = "Ativos (${escala.size})",
            modifier = Modifier
                .width(132.dp)
                .padding(start = 4.dp),
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp
        )

        Row(modifier = Modifier.horizontalScroll(scrollState)) {
            dias.forEach { diaCal ->
                val qtd = escala.count { it.estaTrabalhando(diaCal.diaSemana) }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .width(46.dp)
                        .height(28.dp)
                        .padding(horizontal = 2.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color.White)
                ) {
                    Text(
                        text = "$qtd",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }
            }
            Spacer(modifier = Modifier.width(32.dp))
        }
    }
}