package es.elorrieta.app.gym_app.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import es.elorrieta.app.gym_app.R
import es.elorrieta.app.gym_app.database.AppDatabase
import es.elorrieta.app.gym_app.database.EjercicioEntity
import es.elorrieta.app.gym_app.database.WorkoutEntity
import es.elorrieta.app.gym_app.ui.adapter.SerieItem
import es.elorrieta.app.gym_app.ui.adapter.SeriesAdapter
import es.elorrieta.app.gym_app.util.Niveles
import es.elorrieta.app.gym_app.util.Progreso
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SeriesFragment : Fragment() {
    companion object {
        const val ARG_ID_EJERCICIO = "id_ejercicio"

        // Crea el fragment pasándole el ID del ejercicio en un Bundle
        fun nuevaInstancia(idEjercicio: Long): SeriesFragment {
            val fragment = SeriesFragment()
            val bundle = Bundle()
            bundle.putLong(ARG_ID_EJERCICIO, idEjercicio)
            fragment.arguments = bundle
            return fragment
        }
    }

    private var ejercicioActual: EjercicioEntity? = null
    private var workoutActual: WorkoutEntity? = null
    private var listaSeries: MutableList<SerieItem> = mutableListOf()

    private val adaptador = SeriesAdapter(mutableListOf())

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val view = inflater.inflate(R.layout.fragment_series, container, false)

        // Flecha: volvemos a la pantalla de antes (Ejercicios)
        val btnVolver = view.findViewById<ImageView>(R.id.btnVolver)
        btnVolver.setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        // RecyclerView en vertical con nuestro adapter
        val recycler = view.findViewById<RecyclerView>(R.id.recyclerSeries)
        recycler.layoutManager = LinearLayoutManager(requireContext())
        recycler.adapter = adaptador

        configurarBotonesEjercicio(view)

        cargarDatos(view)

        return view
    }

    // ---------------- CARGAR DATOS ----------------

    private fun cargarDatos(view: View) {
        val contexto = requireContext()

        // Id del ejercicio que nos han pasado (-1 si no hay)
        var idEjercicio = -1L
        val argumentos = arguments
        if (argumentos != null) {
            idEjercicio = argumentos.getLong(ARG_ID_EJERCICIO, -1L)
        }

        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            val db = AppDatabase.getDatabase(contexto)
            var ejercicio: EjercicioEntity? = null
            var workout: WorkoutEntity? = null

            if (idEjercicio != -1L) {
                ejercicio = db.ejercicioDao().getEjercicioById(idEjercicio)
                if (ejercicio != null) {
                    workout = db.workoutDao().getWorkoutById(ejercicio.idWorkout)
                }
            }

            val items = mutableListOf<SerieItem>()
            if (ejercicio != null) {
                val series = db.serieDao().getSeriesByEjercicio(ejercicio.id)
                for (serie in series) {
                    items.add(SerieItem(serie, serie.repeticiones, serie.tiempo))
                }
            }

            val ejercicioEncontrado = ejercicio
            val workoutEncontrado = workout

            // Volvemos al hilo principal para pintar
            launch(Dispatchers.Main) {
                ejercicioActual = ejercicioEncontrado
                workoutActual = workoutEncontrado
                listaSeries = items
                mostrarEjercicio(view)
            }
        }
    }

    // ---------------- PINTAR PANTALLA ----------------

    private fun mostrarEjercicio(view: View) {
        val ejercicio = ejercicioActual ?: return
        val workout = workoutActual

        view.findViewById<TextView>(R.id.txtNombreEjercicioDeSeries).text = ejercicio.nombre

        if (workout != null) {
            val posicion = Niveles.posicion(workout.nivel)
            val color = ContextCompat.getColor(requireContext(), Niveles.colores[posicion])
            view.findViewById<ImageView>(R.id.imgNivel).setColorFilter(color)
            adaptador.colorNivel = color

            val btnVideo = view.findViewById<Button>(R.id.btnVideo)
            if (workout.video.isEmpty()) {
                btnVideo.visibility = View.GONE
            } else {
                btnVideo.visibility = View.VISIBLE
                btnVideo.setOnClickListener {
                    abrirVideo(workout.video)
                }
            }
        }

        var segundosTotales = 0
        for (item in listaSeries) {
            segundosTotales += item.segundos
        }
        val minutosTotales = (segundosTotales + 59) / 60

        view.findViewById<TextView>(R.id.txtResumenEjercicio).text =
            getString(R.string.ejercicio_resumen, listaSeries.size, minutosTotales)

        val completados = if (ejercicio.isCompletado) 1 else 0
        view.findViewById<TextView>(R.id.txtProgreso).text =
            getString(R.string.ejercicios_progreso, completados, 1)

        val barra = view.findViewById<ProgressBar>(R.id.barraProgreso)
        barra.progress = if (ejercicio.isCompletado) 100 else 0

        val txtSinSeries = view.findViewById<TextView>(R.id.txtSinSeries)
        if (listaSeries.isEmpty()) {
            txtSinSeries.visibility = View.VISIBLE
        } else {
            txtSinSeries.visibility = View.GONE
        }

        val txtBadge = view.findViewById<TextView>(R.id.txtBadgeCompletado)
        val btnMarcar = view.findViewById<Button>(R.id.btnMarcarEjercicio)
        val btnDesmarcar = view.findViewById<Button>(R.id.btnDesmarcarEjercicio)

        if (ejercicio.isCompletado) {
            txtBadge.visibility = View.VISIBLE
            btnMarcar.visibility = View.GONE
            btnDesmarcar.visibility = View.VISIBLE
        } else {
            txtBadge.visibility = View.GONE
            btnMarcar.visibility = View.VISIBLE
            btnDesmarcar.visibility = View.GONE
        }

        adaptador.update(listaSeries)
    }

    private fun configurarBotonesEjercicio(view: View) {
        val btnMarcar = view.findViewById<Button>(R.id.btnMarcarEjercicio)
        val btnDesmarcar = view.findViewById<Button>(R.id.btnDesmarcarEjercicio)

        btnMarcar.setOnClickListener {
            cambiarEjercicio(true)
        }

        btnDesmarcar.setOnClickListener {
            cambiarEjercicio(false)
        }
    }

    private fun cambiarEjercicio(completar: Boolean) {
        val ejercicio = ejercicioActual ?: return
        val contexto = requireContext()

        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            val nivelNuevo: Int
            if (completar) {
                nivelNuevo = Progreso.marcarEjercicio(contexto, ejercicio)
            } else {
                nivelNuevo = Progreso.desmarcarEjercicio(contexto, ejercicio)
            }

            launch(Dispatchers.Main) {
                avisarCambioNivel(nivelNuevo, completar)
                val view = getView()
                if (view != null) {
                    cargarDatos(view)
                }
            }
        }
    }

    // Si el nivel ha cambiado, se lo decimos al usuario
    private fun avisarCambioNivel(nivelNuevo: Int, subiendo: Boolean) {
        if (nivelNuevo == -1) {
            return
        }
        val nombreNivel = getString(Niveles.nombres[Niveles.posicion(nivelNuevo)])
        val texto = if (subiendo) {
            getString(R.string.nivel_subido, nombreNivel)
        } else {
            getString(R.string.nivel_bajado, nombreNivel)
        }
        Toast.makeText(requireContext(), texto, Toast.LENGTH_LONG).show()
    }

    private fun abrirVideo(url: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(requireContext(), getString(R.string.error_sin_navegador), Toast.LENGTH_SHORT).show()
        }
    }
}