package ar.tvlimpia.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.delay
import ar.tvlimpia.core.limpieza.Analisis
import ar.tvlimpia.core.limpieza.Origen
import ar.tvlimpia.core.limpieza.PuntoDeRestauracion
import ar.tvlimpia.tv.Controlador
import ar.tvlimpia.tv.Pantalla

@Composable
fun Pantallas(pantalla: Pantalla, controlador: Controlador, abrirAjustes: () -> Unit, abrirDesarrollador: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Fondo).padding(horizontal = 56.dp, vertical = 32.dp)) {
        when (pantalla) {
            Pantalla.Inicio -> Inicio(controlador, abrirAjustes, abrirDesarrollador)
            is Pantalla.Conectando -> Conectando(pantalla.huella, controlador::volverAlInicio)
            is Pantalla.SinConexion -> Mensaje(pantalla.titulo, pantalla.detalle, "Reintentar", controlador::empezar, "Opciones de desarrollador", abrirDesarrollador)
            is Pantalla.Analizando -> Progreso("Analizando tu TV", pantalla.etapa, null)
            is Pantalla.Eleccion -> Eleccion(pantalla, controlador)
            is Pantalla.Trabajando -> Progreso(pantalla.titulo, pantalla.texto, if (pantalla.total == 0) null else pantalla.hecho.toFloat() / pantalla.total)
            is Pantalla.Listo -> Listo(pantalla, controlador)
            is Pantalla.Restaurar -> Restaurar(pantalla.punto, controlador)
            is Pantalla.Error -> Mensaje("Algo salió mal", pantalla.mensaje, "Volver al inicio", controlador::volverAlInicio, null, null)
        }
    }
}

@Composable
private fun Titulo(texto: String) = Text(texto, color = Texto, fontSize = 34.sp, fontWeight = FontWeight.Bold)

@Composable
private fun Cuerpo(texto: String, color: Color = TextoSuave) = Text(texto, color = color, fontSize = 18.sp, lineHeight = 26.sp)

@Composable
private fun Boton(texto: String, onClick: () -> Unit, primario: Boolean = true, foco: FocusRequester? = null) {
    val interaccion = remember { MutableInteractionSource() }
    val enfocado by interaccion.collectIsFocusedAsState()
    val forma = RoundedCornerShape(50)
    var m: Modifier = Modifier.scale(if (enfocado) 1.06f else 1f).border(3.dp, if (enfocado) Texto else Color.Transparent, forma)
    if (foco != null) m = m.focusRequester(foco)
    if (primario) Button(onClick, m, shape = forma, interactionSource = interaccion, colors = ButtonDefaults.buttonColors(containerColor = Acento)) { Text(texto, fontSize = 18.sp) }
    else OutlinedButton(onClick, m, shape = forma, interactionSource = interaccion,
        colors = ButtonDefaults.outlinedButtonColors(containerColor = if (enfocado) Color(0xFF243039) else Color.Transparent)) { Text(texto, fontSize = 18.sp, color = Texto) }
}

@Composable
private fun PedirFoco(foco: FocusRequester) {
    // Un frame después del primer layout, para que la lista no se quede con el foco.
    LaunchedEffect(foco) { delay(120); runCatching { foco.requestFocus() } }
}

@Composable
private fun Inicio(c: Controlador, abrirAjustes: () -> Unit, abrirDesarrollador: () -> Unit) {
    val foco = remember { FocusRequester() }
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(48.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Titulo("TV Limpia")
            Cuerpo("Apaga la publicidad, el rastreo y las apps que nadie pidió, para que tu TV ande más rápido. " +
                "No desinstala nada: todo se puede volver atrás desde esta misma app.", Texto)
            Spacer(Modifier.height(12.dp))
            Boton("Empezar", c::empezar, foco = foco)
            Boton("Restaurar apps apagadas", c::abrirRestaurar, primario = false)
        }
        Column(Modifier.weight(1f).background(Superficie, RoundedCornerShape(16.dp)).padding(24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Antes de empezar (una sola vez)", color = Acento, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Cuerpo("1. Ajustes → Sistema → Información → bajá hasta \"Compilación\" y apretá OK 7 veces.")
            Cuerpo("2. Volvé a Sistema → Opciones de desarrollador → activá \"Depuración por USB\" y, si aparece, \"Depuración de red\" / \"ADB por red\".")
            Cuerpo("3. Volvé acá y elegí Empezar. La TV va a preguntar \"¿Permitir la depuración?\": marcá \"Permitir siempre\" y Aceptar.")
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Boton("Información", abrirAjustes, primario = false)
                Boton("Desarrollador", abrirDesarrollador, primario = false)
            }
        }
    }
    PedirFoco(foco)
}

@Composable
private fun Conectando(huella: String?, cancelar: () -> Unit) {
    val foco = remember { FocusRequester() }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Titulo(if (huella == null) "Conectando con la TV…" else "Aceptá el permiso en la pantalla")
        if (huella == null) LinearProgressIndicator(Modifier.width(420.dp), color = Acento)
        else {
            Cuerpo("Debería aparecer \"¿Permitir la depuración?\". Marcá \"Permitir siempre desde esta computadora\" y elegí Aceptar con el control remoto.", Texto)
            Cuerpo("Huella de la clave: $huella")
        }
        Spacer(Modifier.height(8.dp))
        Boton("Cancelar", cancelar, primario = false, foco = foco)
    }
    PedirFoco(foco)
}

@Composable
private fun Progreso(titulo: String, texto: String, avance: Float?) = Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
    Titulo(titulo)
    Cuerpo(texto, Texto)
    if (avance == null) LinearProgressIndicator(Modifier.width(520.dp), color = Acento)
    else LinearProgressIndicator(progress = { avance }, modifier = Modifier.width(520.dp), color = Acento)
    Cuerpo("No apagues la TV mientras tanto.")
}

@Composable
private fun Mensaje(titulo: String, detalle: String, accion: String, onAccion: () -> Unit, otra: String?, onOtra: (() -> Unit)?) {
    val foco = remember { FocusRequester() }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Titulo(titulo)
        Cuerpo(detalle, Texto)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Boton(accion, onAccion, foco = foco)
            if (otra != null && onOtra != null) Boton(otra, onOtra, primario = false)
        }
    }
    PedirFoco(foco)
}

private fun origen(a: Analisis): String = when (a.origen) {
    Origen.LISTA_PROBADA -> "Usando la lista probada para este modelo (${a.nombreLista})."
    Origen.LISTA_DE_LA_MARCA -> "No hay lista para este modelo: uso la lista segura de la marca ${a.nombreLista} y las apps comunes en muchas TVs."
    Origen.LISTA_GENERICA -> "No hay lista para esta marca todavía: uso las apps que se apagan en muchas TVs. Solo vienen marcadas la publicidad, el rastreo y las demos."
}

@Composable
private fun Eleccion(p: Pantalla.Eleccion, c: Controlador) {
    val foco = remember { FocusRequester() }
    val a = p.analisis
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(40.dp)) {
        Column(Modifier.width(360.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Titulo("Esto encontré")
            Cuerpo("${a.marca} ${a.modelo} · Android ${a.android}", Texto)
            Cuerpo(origen(a))
            Cuerpo("${p.elegidas.size} apps marcadas para apagar · ${a.protegidas.size} protegidas que no se tocan.")
            Spacer(Modifier.height(8.dp))
            Boton(if (p.elegidas.isEmpty()) "Nada para apagar" else "Limpiar ahora (${p.elegidas.size})", c::limpiar, foco = foco)
            Boton("Cancelar", c::volverAlInicio, primario = false)
            Cuerpo("Se guarda un punto de restauración antes de tocar nada.")
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (a.candidatos.isEmpty()) item { Cuerpo("No encontré nada para apagar: esta TV ya está limpia.", Texto) }
            for ((categoria, lista) in a.porCategoria()) {
                item(key = "t-${categoria.name}") {
                    Text(categoria.titulo, color = Acento, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
                }
                items(lista, key = { it.pkg.value }) { cand ->
                    Fila(cand.nombre, cand.descripcion.ifBlank { cand.pkg.value }, cand.pkg in p.elegidas) { c.alternar(cand.pkg) }
                }
            }
        }
    }
    PedirFoco(foco)
}

@Composable
private fun Fila(nombre: String, detalle: String, marcada: Boolean, onToggle: () -> Unit) {
    val interaccion = remember { MutableInteractionSource() }
    val enfocada by interaccion.collectIsFocusedAsState()
    Row(
        Modifier.fillMaxWidth()
            .background(if (enfocada) Color(0xFF243039) else Superficie, RoundedCornerShape(10.dp))
            .border(2.dp, if (enfocada) Acento else Color.Transparent, RoundedCornerShape(10.dp))
            .toggleable(value = marcada, interactionSource = interaccion, indication = null, role = Role.Checkbox, onValueChange = { onToggle() })
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(marcada, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = Acento))
        Spacer(Modifier.width(14.dp))
        Column {
            Text(nombre, color = Texto, fontSize = 18.sp)
            Text(detalle, color = TextoSuave, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun Listo(p: Pantalla.Listo, c: Controlador) {
    val foco = remember { FocusRequester() }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Titulo(p.titulo)
        Cuerpo("${p.cambiadas} apps cambiadas.", Texto)
        if (p.rechazadas.isNotEmpty()) Cuerpo("No se tocaron por seguridad: ${p.rechazadas.joinToString()}", Alerta)
        if (p.fallos.isNotEmpty()) Cuerpo("Con problemas:\n" + p.fallos.take(8).joinToString("\n"), Alerta)
        Cuerpo("Recomendado: reiniciá la TV (mantené apretado el botón de encendido → Reiniciar) para liberar memoria.")
        Cuerpo("Para volver atrás, abrí TV Limpia → Restaurar apps apagadas. Cuando termines, podés desactivar las Opciones de desarrollador.")
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Boton("Volver al inicio", c::volverAlInicio, foco = foco)
            Boton("Ver apps apagadas", c::abrirRestaurar, primario = false)
        }
    }
    PedirFoco(foco)
}

@Composable
private fun Restaurar(punto: PuntoDeRestauracion, c: Controlador) {
    val foco = remember { FocusRequester() }
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(40.dp)) {
        Column(Modifier.width(360.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Titulo("Apps apagadas")
            Cuerpo("${punto.paquetes().size} apps apagadas por TV Limpia en ${punto.marca} ${punto.modelo}. Elegí una para encenderla o volvé todo atrás.")
            Boton("Restaurar todo", c::restaurarTodo, foco = foco)
            Boton("Volver", c::volverAlInicio, primario = false)
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(punto.paquetes(), key = { it }) { pkg ->
                val interaccion = remember { MutableInteractionSource() }
                val enfocada by interaccion.collectIsFocusedAsState()
                Row(
                    Modifier.fillMaxWidth()
                        .background(if (enfocada) Color(0xFF243039) else Superficie, RoundedCornerShape(10.dp))
                        .border(2.dp, if (enfocada) Acento else Color.Transparent, RoundedCornerShape(10.dp))
                        .toggleable(value = false, interactionSource = interaccion, indication = null, role = Role.Button, onValueChange = { c.restaurarUna(pkg) })
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(c.nombre(pkg), color = Texto, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(pkg, color = TextoSuave, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text("Encender", color = Acento, fontSize = 16.sp)
                }
            }
        }
    }
    PedirFoco(foco)
}
