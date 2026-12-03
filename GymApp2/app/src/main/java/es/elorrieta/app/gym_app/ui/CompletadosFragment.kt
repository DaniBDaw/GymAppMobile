// =====================================================================
// CompletadosFragment (extra, no lo pide la rúbrica)
// Historial de los workouts que el usuario ha completado:
//  - Resumen arriba: nº de workouts completados y minutos totales
//  - Filtro por nivel con chips (Todos + 5 niveles)
//  - Lista (RecyclerView) con una tarjeta del color de cada nivel
//  - Mensaje de "sin datos" si no hay ninguno (o ninguno con ese filtro)
//  - Pulsar una tarjeta abre los ejercicios de ese workout
// =====================================================================
package es.elorrieta.app.gym_app.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import es.elorrieta.app.gym_app.R
import es.elorrieta.app.gym_app.database.AppDatabase
import es.elorrieta.app.gym_app.ui.adapter.CompletadoItem
import es.elorrieta.app.gym_app.ui.adapter.CompletadosAdapter
import es.elorrieta.app.gym_app.util.Ajustes
import es.elorrieta.app.gym_app.util.MenuInferior
import es.elorrieta.app.gym_app.util.Niveles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class CompletadosFragment : Fragment() {

    private lateinit var adapter: CompletadosAdapter
    private lateinit var lista: RecyclerView
    private lateinit var vacio: LinearLayout

    // Todos los completados (sin filtrar) y el filtro actual (-1 = todos)
    private var todos = listOf<CompletadoItem>()
    private var filtroNivel = -1
    private val chips = mutableListOf<TextView>()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val view = inflater.inflate(R.layout.fragment_completados, container, false)

        lista = view.findViewById(R.id.listaCompletados)
        vacio = view.findViewById(R.id.vacioCompletados)

        // Al pulsar una tarjeta se abren sus ejercicios
        adapter = CompletadosAdapter(listOf()) { item ->
            MenuInferior.abrirSubpantalla(
                requireActivity() as AppCompatActivity,
                EjerciciosFragment.nuevaInstancia(item.id)
            )
        }
        lista.layoutManager = LinearLayoutManager(requireContext())
        lista.adapter = adapter

        crearFiltros(view)
        cargarDatos(view)

        return view
    }

    // ---------------- CARGAR DATOS ----------------

    private fun cargarDatos(view: View) {
        val contexto = requireContext()

        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            val db = AppDatabase.getDatabase(contexto)
            val usuario = db.usuarioDao().getUserById(Ajustes.leerIdUsuario(contexto))

            val completados = mutableListOf<CompletadoItem>()
            var minutosTotales = 0

            if (usuario != null) {
                val workouts = db.workoutDao().getWorkoutUser(usuario.id)

                for (workout in workouts) {
                    if (workout.isCompletado) {
                        // Ejercicios y tiempo total de ese workout
                        val ejercicios = db.ejercicioDao().getEjerciciosByWorkout(workout.id)
                        var segundos = 0
                        for (ejercicio in ejercicios) {
                            val series = db.serieDao().getSeriesByEjercicio(ejercicio.id)
                            for (serie in series) {
                                segundos = segundos + serie.tiempo
                            }
                        }
                        val minutos = (segundos + 59) / 60
                        minutosTotales = minutosTotales + minutos

                        completados.add(
                            CompletadoItem(workout.id, workout.nombre, workout.nivel, minutos, ejercicios.size)
                        )
                    }
                }
            }

            // Ordenados por nivel (de novato a experto)
            val ordenados = completados.sortedBy { it.nivel }
            val total = minutosTotales

            launch(Dispatchers.Main) {
                todos = ordenados
                view.findViewById<TextView>(R.id.txtResumenCompletados).text =
                    getString(R.string.completados_resumen, ordenados.size, total)
                aplicarFiltro()
            }
        }
    }

    // ---------------- FILTRO ----------------

    // Crea los chips: "Todos" + uno por cada nivel
    private fun crearFiltros(view: View) {
        val fila = view.findViewById<LinearLayout>(R.id.filaFiltrosCompletados)
        fila.removeAllViews()
        chips.clear()

        for (i in -1..4) {
            val chip = TextView(requireContext())
            if (i == -1) {
                chip.setText(R.string.completados_todos)
            } else {
                chip.setText(Niveles.nombres[i])
            }
            chip.textSize = 14f
            chip.setPadding(dp(16), dp(8), dp(16), dp(8))

            val parametros = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            parametros.marginEnd = dp(8)
            chip.layoutParams = parametros

            // Cada chip guarda su nivel para saber cuál se ha pulsado
            val nivelChip = i
            chip.setOnClickListener(object : View.OnClickListener {
                override fun onClick(v: View) {
                    filtroNivel = nivelChip
                    aplicarFiltro()
                }
            })

            chips.add(chip)
            fila.addView(chip)
        }
        pintarChips()
    }

    // Marca el chip activo y deja los demás normales
    private fun pintarChips() {
        for (i in 0 until chips.size) {
            val chip = chips[i]
            val nivelChip = i - 1   // el primero es "Todos" (-1)
            if (nivelChip == filtroNivel) {
                chip.setBackgroundResource(R.drawable.fondo_chip_activo)
                chip.setTextColor(ContextCompat.getColor(requireContext(), R.color.boton_principal_texto))
            } else {
                chip.setBackgroundResource(R.drawable.fondo_chip)
                chip.setTextColor(ContextCompat.getColor(requireContext(), R.color.texto_principal))
            }
        }
    }

    // Filtra la lista según el chip elegido y muestra lista o "sin datos"
    private fun aplicarFiltro() {
        val filtrados = mutableListOf<CompletadoItem>()
        for (item in todos) {
            if (filtroNivel == -1 || Niveles.posicion(item.nivel) == filtroNivel) {
                filtrados.add(item)
            }
        }

        adapter.update(filtrados)
        pintarChips()

        if (filtrados.isEmpty()) {
            lista.visibility = View.GONE
            vacio.visibility = View.VISIBLE
        } else {
            lista.visibility = View.VISIBLE
            vacio.visibility = View.GONE
        }
    }

    // Pasa dp a píxeles
    private fun dp(valor: Int): Int {
        return (valor * resources.displayMetrics.density).toInt()
    }
}