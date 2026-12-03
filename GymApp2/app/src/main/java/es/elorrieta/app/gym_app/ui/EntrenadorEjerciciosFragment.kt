// =====================================================================
// EntrenadorEjerciciosFragment
// Solo para entrenadores. CRUD de los ejercicios de UN workout en ROOM:
//  - Ver la lista (ordenada por "orden")
//  - Crear ejercicio nuevo (se añade al final)
//  - Editarlo (nombre y descripción)
//  - Borrarlo (con aviso "¿Seguro?")
// Se abre desde EntrenadorFragment pasándole el id del workout.
// =====================================================================
package es.elorrieta.app.gym_app.ui

import android.content.DialogInterface
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import es.elorrieta.app.gym_app.R
import es.elorrieta.app.gym_app.database.AppDatabase
import es.elorrieta.app.gym_app.database.EjercicioEntity
import es.elorrieta.app.gym_app.ui.adapter.EntrenadorAdapter
import es.elorrieta.app.gym_app.ui.adapter.FilaEntrenador
import es.elorrieta.app.gym_app.util.Niveles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class EntrenadorEjerciciosFragment : Fragment() {

    companion object {
        const val ARG_ID_WORKOUT = "id_workout"

        // Crea el fragment pasándole el id del workout en un Bundle
        fun nuevaInstancia(idWorkout: Long): EntrenadorEjerciciosFragment {
            val fragment = EntrenadorEjerciciosFragment()
            val bundle = Bundle()
            bundle.putLong(ARG_ID_WORKOUT, idWorkout)
            fragment.arguments = bundle
            return fragment
        }
    }

    private var idWorkout = -1L
    private var listaEjercicios: MutableList<EjercicioEntity> = mutableListOf()

    private val adaptador = EntrenadorAdapter(mutableListOf(), object : EntrenadorAdapter.FilaListener {
        override fun alPulsar(fila: FilaEntrenador) {
            // Pulsar la fila también abre la edición
            alEditar(fila)
        }

        override fun alEditar(fila: FilaEntrenador) {
            val ejercicio = buscarEjercicio(fila.id)
            if (ejercicio != null) {
                mostrarDialogoEjercicio(ejercicio)
            }
        }

        override fun alBorrar(fila: FilaEntrenador) {
            confirmarBorrar(fila.id)
        }
    })

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val view = inflater.inflate(R.layout.fragment_entrenador_ejercicios, container, false)

        val argumentos = arguments
        if (argumentos != null) {
            idWorkout = argumentos.getLong(ARG_ID_WORKOUT, -1L)
        }

        val btnVolver = view.findViewById<ImageView>(R.id.btnVolver)
        btnVolver.setOnClickListener(object : View.OnClickListener {
            override fun onClick(v: View) {
                parentFragmentManager.popBackStack()
            }
        })

        val btnNuevo = view.findViewById<Button>(R.id.btnNuevoEjercicio)
        btnNuevo.setOnClickListener(object : View.OnClickListener {
            override fun onClick(v: View) {
                mostrarDialogoEjercicio(null)
            }
        })

        val recycler = view.findViewById<RecyclerView>(R.id.recyclerEjerciciosEntrenador)
        recycler.layoutManager = LinearLayoutManager(requireContext())
        recycler.adapter = adaptador

        cargarDatos()

        return view
    }

    // ---------------- CARGAR (READ) ----------------

    private fun cargarDatos() {
        val contexto = requireContext()

        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            val db = AppDatabase.getDatabase(contexto)
            val workout = db.workoutDao().getWorkoutById(idWorkout)

            val ejercicios = mutableListOf<EjercicioEntity>()
            val filas = mutableListOf<FilaEntrenador>()
            var color = ContextCompat.getColor(contexto, R.color.linea)

            if (workout != null) {
                color = ContextCompat.getColor(contexto, Niveles.colores[Niveles.posicion(workout.nivel)])

                val lista = db.ejercicioDao().getEjerciciosByWorkout(workout.id).sortedBy { it.orden }
                for (ejercicio in lista) {
                    val series = db.serieDao().getSeriesByEjercicio(ejercicio.id)
                    var segundos = 0
                    for (serie in series) {
                        segundos = segundos + serie.tiempo
                    }
                    val minutos = (segundos + 59) / 60
                    val subtitulo = contexto.getString(R.string.ejercicio_resumen, series.size, minutos)

                    ejercicios.add(ejercicio)
                    filas.add(FilaEntrenador(ejercicio.id, ejercicio.nombre, subtitulo, color))
                }
            }

            launch(Dispatchers.Main) {
                val view = getView()
                if (workout == null || view == null) {
                    mostrarMensaje(R.string.error_bd)
                    return@launch
                }
                view.findViewById<TextView>(R.id.txtNombreWorkout).text = workout.nombre

                listaEjercicios = ejercicios
                adaptador.update(filas)

                val txtSin = view.findViewById<TextView>(R.id.txtSinEjercicios)
                if (filas.isEmpty()) {
                    txtSin.visibility = View.VISIBLE
                } else {
                    txtSin.visibility = View.GONE
                }
            }
        }
    }

    private fun buscarEjercicio(id: Long): EjercicioEntity? {
        for (ejercicio in listaEjercicios) {
            if (ejercicio.id == id) {
                return ejercicio
            }
        }
        return null
    }

    // ---------------- CREAR / EDITAR (CREATE / UPDATE) ----------------

    // Si ejercicio es null -> crear uno nuevo; si no -> editar ese
    private fun mostrarDialogoEjercicio(ejercicio: EjercicioEntity?) {
        val vista = layoutInflater.inflate(R.layout.dialog_ejercicio, null)
        val etNombre = vista.findViewById<EditText>(R.id.etNombreEjercicio)
        val etDesc = vista.findViewById<EditText>(R.id.etDescEjercicio)

        var titulo = R.string.entrenador_nuevo_ejercicio
        if (ejercicio != null) {
            titulo = R.string.editar
            etNombre.setText(ejercicio.nombre)
            etDesc.setText(ejercicio.desc)
        }

        val dialogo = AlertDialog.Builder(requireContext())
            .setTitle(titulo)
            .setView(vista)
            .setPositiveButton(R.string.guardar, null)
            .setNegativeButton(R.string.cancelar, null)
            .create()
        dialogo.show()

        // Si falta algo, el diálogo no se cierra
        dialogo.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(object : View.OnClickListener {
            override fun onClick(v: View) {
                val nombre = etNombre.text.toString().trim()
                val desc = etDesc.text.toString().trim()

                if (nombre.isEmpty()) {
                    etNombre.error = getString(R.string.error_campos_vacios)
                    return
                }
                if (desc.isEmpty()) {
                    etDesc.error = getString(R.string.error_campos_vacios)
                    return
                }

                guardarEjercicio(ejercicio, nombre, desc)
                dialogo.dismiss()
            }
        })
    }

    private fun guardarEjercicio(ejercicio: EjercicioEntity?, nombre: String, desc: String) {
        val contexto = requireContext()

        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            val dao = AppDatabase.getDatabase(contexto).ejercicioDao()

            if (ejercicio == null) {
                // CREATE: va al final, con orden = el mayor + 1
                var ordenMayor = 0
                for (e in dao.getEjerciciosByWorkout(idWorkout)) {
                    if (e.orden > ordenMayor) {
                        ordenMayor = e.orden
                    }
                }
                dao.insertEjercicio(
                    EjercicioEntity(
                        idWorkout = idWorkout,
                        nombre = nombre,
                        desc = desc,
                        orden = ordenMayor + 1,
                        isCompletado = false
                    )
                )
            } else {
                // UPDATE
                dao.updateEjercicio(ejercicio.copy(nombre = nombre, desc = desc))
            }

            launch(Dispatchers.Main) {
                mostrarMensaje(R.string.entrenador_guardado)
                cargarDatos()
            }
        }
    }

    // ---------------- BORRAR (DELETE) ----------------

    private fun confirmarBorrar(idEjercicio: Long) {
        AlertDialog.Builder(requireContext())
            .setMessage(R.string.confirmar_borrar)
            .setPositiveButton(R.string.borrar, object : DialogInterface.OnClickListener {
                override fun onClick(dialog: DialogInterface, which: Int) {
                    borrarEjercicio(idEjercicio)
                }
            })
            .setNegativeButton(R.string.cancelar, null)
            .show()
    }

    private fun borrarEjercicio(idEjercicio: Long) {
        val contexto = requireContext()
        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            val dao = AppDatabase.getDatabase(contexto).ejercicioDao()
            val ejercicio = dao.getEjercicioById(idEjercicio)
            if (ejercicio != null) {
                // Sus series se borran solas (CASCADE)
                dao.deleteEjercicio(ejercicio)
            }

            launch(Dispatchers.Main) {
                mostrarMensaje(R.string.entrenador_borrado)
                cargarDatos()
            }
        }
    }

    private fun mostrarMensaje(idTexto: Int) {
        Toast.makeText(requireContext(), getString(idTexto), Toast.LENGTH_SHORT).show()
    }
}