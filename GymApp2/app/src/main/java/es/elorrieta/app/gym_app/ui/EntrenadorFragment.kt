// =====================================================================
// EntrenadorFragment
// Solo para entrenadores (se entra desde Workouts). CRUD de workouts en ROOM:
//  - Ver la lista (con filtro por nivel)
//  - Crear un workout nuevo (se crea SIN ejercicios)
//  - Editarlo (nombre, descripción, nivel, vídeo opcional)
//  - Borrarlo (con aviso "¿Seguro?"; sus ejercicios se borran en cascada)
// Pulsar un workout abre la gestión de sus ejercicios.
// =====================================================================
package es.elorrieta.app.gym_app.ui

import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import androidx.appcompat.app.AppCompatActivity
import es.elorrieta.app.gym_app.util.MenuInferior
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Spinner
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
import es.elorrieta.app.gym_app.database.UsuarioEntity
import es.elorrieta.app.gym_app.database.WorkoutEntity
import es.elorrieta.app.gym_app.ui.adapter.EntrenadorAdapter
import es.elorrieta.app.gym_app.ui.adapter.FilaEntrenador
import es.elorrieta.app.gym_app.util.Ajustes
import es.elorrieta.app.gym_app.util.DatosIniciales
import es.elorrieta.app.gym_app.util.Niveles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class EntrenadorFragment : Fragment() {

    // Entrenador logueado
    private var usuarioActual: UsuarioEntity? = null

    // Workouts y sus filas (mismo orden en las dos listas)
    private var listaWorkouts: MutableList<WorkoutEntity> = mutableListOf()
    private var listaFilas: MutableList<FilaEntrenador> = mutableListOf()

    // Filtro por nivel (-1 = TODOS)
    private var nivelFiltro = -1
    private val botonesFiltro = mutableListOf<TextView>()

    // Adapter de la lista; aquí recibimos los clics
    private val adaptador = EntrenadorAdapter(mutableListOf(), object : EntrenadorAdapter.FilaListener {
        override fun alPulsar(fila: FilaEntrenador) {
            // Abrimos la gestión de ejercicios de este workout
            MenuInferior.abrirSubpantalla(
                requireActivity() as AppCompatActivity,
                EntrenadorEjerciciosFragment.nuevaInstancia(fila.id)
            )
        }

        override fun alEditar(fila: FilaEntrenador) {
            val workout = buscarWorkout(fila.id)
            if (workout != null) {
                mostrarDialogoWorkout(workout)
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
        val view = inflater.inflate(R.layout.fragment_entrenador, container, false)

        // Flecha: volvemos a Workouts
        val btnVolver = view.findViewById<ImageView>(R.id.btnVolver)
        btnVolver.setOnClickListener(object : View.OnClickListener {
            override fun onClick(v: View) {
                parentFragmentManager.popBackStack()
            }
        })

        // Botón "Nuevo workout": abre el diálogo vacío
        val btnNuevo = view.findViewById<Button>(R.id.btnNuevoWorkout)
        btnNuevo.setOnClickListener(object : View.OnClickListener {
            override fun onClick(v: View) {
                mostrarDialogoWorkout(null)
            }
        })

        val recycler = view.findViewById<RecyclerView>(R.id.recyclerEntrenador)
        recycler.layoutManager = LinearLayoutManager(requireContext())
        recycler.adapter = adaptador

        crearFiltro(view)
        cargarDatos()

        return view
    }

    // ---------------- CARGAR (READ) ----------------

    private fun cargarDatos() {
        val contexto = requireContext()

        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            val db = AppDatabase.getDatabase(contexto)
            val usuario = db.usuarioDao().getUserById(Ajustes.leerIdUsuario(contexto))

            val workouts = mutableListOf<WorkoutEntity>()
            val filas = mutableListOf<FilaEntrenador>()

            // Pantalla restringida: solo entrenadores
            if (usuario != null && usuario.isEntrenador) {
                DatosIniciales.crearCatalogoSiHaceFalta(contexto, usuario.id)

                val lista = db.workoutDao().getWorkoutUser(usuario.id).sortedBy { it.nivel }
                for (workout in lista) {
                    // Nº de ejercicios y minutos (suma de las series)
                    val ejercicios = db.ejercicioDao().getEjerciciosByWorkout(workout.id)
                    var segundos = 0
                    for (ejercicio in ejercicios) {
                        val series = db.serieDao().getSeriesByEjercicio(ejercicio.id)
                        for (serie in series) {
                            segundos = segundos + serie.tiempo
                        }
                    }
                    val minutos = (segundos + 59) / 60

                    val posicion = Niveles.posicion(workout.nivel)
                    val nombreNivel = contexto.getString(Niveles.nombres[posicion])
                    val subtitulo = contexto.getString(R.string.workout_resumen, nombreNivel, ejercicios.size, minutos)
                    val color = ContextCompat.getColor(contexto, Niveles.colores[posicion])

                    workouts.add(workout)
                    filas.add(FilaEntrenador(workout.id, workout.nombre, subtitulo, color))
                }
            }

            launch(Dispatchers.Main) {
                if (usuario == null || !usuario.isEntrenador) {
                    // Si no es entrenador, fuera de aquí
                    mostrarMensaje(R.string.error_bd)
                    parentFragmentManager.popBackStack()
                } else {
                    usuarioActual = usuario
                    mostrarNivelUsuario(usuario)
                    listaWorkouts = workouts
                    listaFilas = filas
                    refrescarLista()
                }
            }
        }
    }

    private fun buscarWorkout(id: Long): WorkoutEntity? {
        for (workout in listaWorkouts) {
            if (workout.id == id) {
                return workout
            }
        }
        return null
    }

    // ---------------- CREAR / EDITAR (CREATE / UPDATE) ----------------

    // Si workout es null -> crear uno nuevo; si no -> editar ese
    private fun mostrarDialogoWorkout(workout: WorkoutEntity?) {
        val vista = layoutInflater.inflate(R.layout.dialog_workout, null)
        val etNombre = vista.findViewById<EditText>(R.id.etNombreWorkout)
        val etDesc = vista.findViewById<EditText>(R.id.etDescWorkout)
        val spNivel = vista.findViewById<Spinner>(R.id.spNivelWorkout)
        val etVideo = vista.findViewById<EditText>(R.id.etVideoWorkout)

        // Desplegable con los nombres de los 5 niveles
        val nombresNiveles = mutableListOf<String>()
        for (i in 0..4) {
            nombresNiveles.add(getString(Niveles.nombres[i]))
        }
        spNivel.adapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_dropdown_item, nombresNiveles)

        // Si editamos, rellenamos con los datos actuales
        var titulo = R.string.entrenador_nuevo_workout
        if (workout != null) {
            titulo = R.string.editar
            etNombre.setText(workout.nombre)
            etDesc.setText(workout.desc)
            spNivel.setSelection(Niveles.posicion(workout.nivel))
            etVideo.setText(workout.video)
        }

        val dialogo = AlertDialog.Builder(requireContext())
            .setTitle(titulo)
            .setView(vista)
            .setPositiveButton(R.string.guardar, null)
            .setNegativeButton(R.string.cancelar, null)
            .create()
        dialogo.show()

        // Lo hacemos así para que, si falta algo, el diálogo NO se cierre
        dialogo.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(object : View.OnClickListener {
            override fun onClick(v: View) {
                val nombre = etNombre.text.toString().trim()
                val desc = etDesc.text.toString().trim()
                val nivel = spNivel.selectedItemPosition
                val video = etVideo.text.toString().trim()   // opcional

                if (nombre.isEmpty()) {
                    etNombre.error = getString(R.string.error_campos_vacios)
                    return
                }
                if (desc.isEmpty()) {
                    etDesc.error = getString(R.string.error_campos_vacios)
                    return
                }

                guardarWorkout(workout, nombre, desc, nivel, video)
                dialogo.dismiss()
            }
        })
    }

    private fun guardarWorkout(workout: WorkoutEntity?, nombre: String, desc: String, nivel: Int, video: String) {
        val usuario = usuarioActual
        if (usuario == null) {
            return
        }
        val contexto = requireContext()

        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            val dao = AppDatabase.getDatabase(contexto).workoutDao()

            if (workout == null) {
                // CREATE: nuevo workout, sin ejercicios
                dao.insertWorkout(
                    WorkoutEntity(
                        idUsuario = usuario.id,
                        nombre = nombre,
                        desc = desc,
                        nivel = nivel,
                        isCompletado = false,
                        video = video
                    )
                )
            } else {
                // UPDATE: copia del workout con los datos nuevos
                dao.updateWorkout(workout.copy(nombre = nombre, desc = desc, nivel = nivel, video = video))
            }

            launch(Dispatchers.Main) {
                mostrarMensaje(R.string.entrenador_guardado)
                cargarDatos()
            }
        }
    }

    // ---------------- BORRAR (DELETE) ----------------

    private fun confirmarBorrar(idWorkout: Long) {
        AlertDialog.Builder(requireContext())
            .setMessage(R.string.confirmar_borrar)
            .setPositiveButton(R.string.borrar, object : android.content.DialogInterface.OnClickListener {
                override fun onClick(dialog: android.content.DialogInterface, which: Int) {
                    borrarWorkout(idWorkout)
                }
            })
            .setNegativeButton(R.string.cancelar, null)
            .show()
    }

    private fun borrarWorkout(idWorkout: Long) {
        val contexto = requireContext()
        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            val dao = AppDatabase.getDatabase(contexto).workoutDao()
            val workout = dao.getWorkoutById(idWorkout)
            if (workout != null) {
                // Sus ejercicios y series se borran solos (CASCADE en la BD)
                dao.deleteWorkout(workout)
            }

            launch(Dispatchers.Main) {
                mostrarMensaje(R.string.entrenador_borrado)
                cargarDatos()
            }
        }
    }

    // ---------------- PINTAR ----------------

    private fun mostrarNivelUsuario(usuario: UsuarioEntity) {
        val view = getView()
        if (view == null) {
            return
        }
        val posicion = Niveles.posicion(usuario.nivel)
        val color = ContextCompat.getColor(requireContext(), Niveles.colores[posicion])

        val txtNivel = view.findViewById<TextView>(R.id.txtNivelUsuario)
        txtNivel.setText(Niveles.nombres[posicion])
        txtNivel.setTextColor(color)
        view.findViewById<ImageView>(R.id.imgNivelUsuario).setColorFilter(color)
    }

    // Aplica el filtro por nivel y repinta
    private fun refrescarLista() {
        val filasFiltradas = mutableListOf<FilaEntrenador>()
        for (i in 0 until listaWorkouts.size) {
            if (nivelFiltro == -1 || listaWorkouts[i].nivel == nivelFiltro) {
                filasFiltradas.add(listaFilas[i])
            }
        }
        adaptador.update(filasFiltradas)

        val view = getView()
        if (view != null) {
            view.findViewById<TextView>(R.id.txtDisponibles).text =
                getString(R.string.workouts_disponibles, filasFiltradas.size)

            val txtSin = view.findViewById<TextView>(R.id.txtSinWorkouts)
            if (filasFiltradas.isEmpty()) {
                txtSin.visibility = View.VISIBLE
            } else {
                txtSin.visibility = View.GONE
            }
        }
    }

    // ---------------- FILTRO POR NIVEL ----------------

    private fun crearFiltro(view: View) {
        val contenedor = view.findViewById<LinearLayout>(R.id.filtroNiveles)
        contenedor.removeAllViews()
        botonesFiltro.clear()

        val margen = (8 * resources.displayMetrics.density).toInt()
        val relleno = (14 * resources.displayMetrics.density).toInt()

        for (nivel in -1..4) {
            val boton = TextView(requireContext())
            if (nivel == -1) {
                boton.setText(R.string.workouts_todos)
            } else {
                boton.setText(Niveles.nombres[nivel])
            }
            boton.textSize = 11f
            boton.isAllCaps = true
            boton.gravity = Gravity.CENTER
            boton.setPadding(relleno, 0, relleno, 0)

            val parametros = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.MATCH_PARENT
            )
            parametros.marginEnd = margen
            boton.layoutParams = parametros

            boton.setOnClickListener(object : View.OnClickListener {
                override fun onClick(v: View) {
                    nivelFiltro = nivel
                    pintarFiltro()
                    refrescarLista()
                }
            })

            contenedor.addView(boton)
            botonesFiltro.add(boton)
        }
        pintarFiltro()
    }

    private fun pintarFiltro() {
        for (i in 0 until botonesFiltro.size) {
            val boton = botonesFiltro[i]
            val nivel = i - 1

            if (nivel == nivelFiltro) {
                boton.setBackgroundResource(R.drawable.fondo_chip_activo)
                boton.setTextColor(ContextCompat.getColor(requireContext(), R.color.boton_principal_texto))
            } else {
                boton.setBackgroundResource(R.drawable.fondo_chip)
                if (nivel == -1) {
                    boton.setTextColor(ContextCompat.getColor(requireContext(), R.color.texto_principal))
                } else {
                    boton.setTextColor(ContextCompat.getColor(requireContext(), Niveles.colores[nivel]))
                }
            }
        }
    }

    private fun mostrarMensaje(idTexto: Int) {
        Toast.makeText(requireContext(), getString(idTexto), Toast.LENGTH_SHORT).show()
    }
}