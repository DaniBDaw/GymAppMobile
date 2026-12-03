// =====================================================================
// HomeFragment (extra, no lo pide la rúbrica)
// Panel de inicio del usuario:
//  - Cabecera: foto, "¡Bienvenido!", nombre y botón de cerrar sesión
//  - Nº de workouts completados y tiempo total entrenado
//  - Barra de niveles: el actual marcado con "TÚ" y los superiores con candado
//  - Workout recomendado (al azar): primero uno sin completar de su nivel,
//    si no hay, uno del nivel siguiente, y si no, cualquiera sin completar.
//  - Consejo del día (sale de un string-array, cambia cada día)
//  - Continúa donde lo dejaste: el workout empezado con más progreso
// =====================================================================
package es.elorrieta.app.gym_app.ui

import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import es.elorrieta.app.gym_app.R
import es.elorrieta.app.gym_app.database.AppDatabase
import es.elorrieta.app.gym_app.database.UsuarioEntity
import es.elorrieta.app.gym_app.database.WorkoutEntity
import es.elorrieta.app.gym_app.util.Ajustes
import es.elorrieta.app.gym_app.util.DatosIniciales
import es.elorrieta.app.gym_app.util.MenuInferior
import es.elorrieta.app.gym_app.util.Niveles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import java.util.Calendar
import kotlin.random.Random

class HomeFragment : Fragment() {

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val view = inflater.inflate(R.layout.fragment_home, container, false)

        // Cerrar sesión: olvidamos el usuario y volvemos al Login
        val btnLogout = view.findViewById<ImageView>(R.id.btnLogoutHome)
        btnLogout.setOnClickListener(object : View.OnClickListener {
            override fun onClick(v: View) {
                Ajustes.guardarIdUsuario(requireContext(), -1L)
                MenuInferior.mostrarLogin(requireActivity() as AppCompatActivity)
            }
        })

        mostrarConsejo(view)
        cargarDatos(view)

        return view
    }

    // ---------------- CARGAR DATOS ----------------

    private fun cargarDatos(view: View) {
        val contexto = requireContext()

        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            val db = AppDatabase.getDatabase(contexto)
            val usuario = db.usuarioDao().getUserById(Ajustes.leerIdUsuario(contexto))

            var completados = 0
            var segundosTotales = 0
            var recomendado: WorkoutEntity? = null
            var ejerciciosRecomendado = 0
            var minutosRecomendado = 0
            var foto: Bitmap? = null

            // Workout a medias (el que tenga más % hecho)
            var aMedias: WorkoutEntity? = null
            var hechosAMedias = 0
            var totalAMedias = 0
            var mejorPorcentaje = 0

            if (usuario != null) {
                DatosIniciales.crearCatalogoSiHaceFalta(contexto, usuario.id)
                val workouts = db.workoutDao().getWorkoutUser(usuario.id)

                for (workout in workouts) {
                    if (workout.isCompletado) {
                        completados = completados + 1
                    }

                    val ejercicios = db.ejercicioDao().getEjerciciosByWorkout(workout.id)
                    var hechos = 0
                    for (ejercicio in ejercicios) {
                        if (ejercicio.isCompletado) {
                            hechos = hechos + 1
                            // Tiempo entrenado = series de los ejercicios completados
                            val series = db.serieDao().getSeriesByEjercicio(ejercicio.id)
                            for (serie in series) {
                                segundosTotales = segundosTotales + serie.tiempo
                            }
                        }
                    }

                    // ¿Está empezado pero sin terminar?
                    if (!workout.isCompletado && hechos > 0 && hechos < ejercicios.size) {
                        val porcentaje = hechos * 100 / ejercicios.size
                        if (porcentaje > mejorPorcentaje) {
                            mejorPorcentaje = porcentaje
                            aMedias = workout
                            hechosAMedias = hechos
                            totalAMedias = ejercicios.size
                        }
                    }
                }

                // Workout recomendado
                recomendado = elegirRecomendado(workouts, usuario.nivel)
                if (recomendado != null) {
                    val ejercicios = db.ejercicioDao().getEjerciciosByWorkout(recomendado.id)
                    ejerciciosRecomendado = ejercicios.size
                    var segundos = 0
                    for (ejercicio in ejercicios) {
                        val series = db.serieDao().getSeriesByEjercicio(ejercicio.id)
                        for (serie in series) {
                            segundos = segundos + serie.tiempo
                        }
                    }
                    minutosRecomendado = (segundos + 59) / 60
                }

                // Foto del usuario (la misma que en Perfil: foto_ID.png)
                val fichero = File(contexto.filesDir, "foto_" + usuario.id + ".png")
                if (fichero.exists()) {
                    foto = BitmapFactory.decodeFile(fichero.absolutePath)
                }
            }

            val workoutRecomendado = recomendado
            val fotoUsuario = foto
            val totalCompletados = completados
            val minutosTotales = segundosTotales / 60
            val numEjercicios = ejerciciosRecomendado
            val minutos = minutosRecomendado
            val workoutAMedias = aMedias
            val hechos = hechosAMedias
            val total = totalAMedias

            launch(Dispatchers.Main) {
                if (usuario == null) {
                    return@launch
                }
                mostrarCabecera(view, usuario, fotoUsuario)
                mostrarEstadisticas(view, totalCompletados, minutosTotales)
                pintarNiveles(view, usuario.nivel)
                mostrarRecomendado(view, workoutRecomendado, numEjercicios, minutos)
                mostrarContinuar(view, workoutAMedias, hechos, total)
            }
        }
    }

    // Elige un workout al azar siguiendo el orden de preferencia
    private fun elegirRecomendado(workouts: List<WorkoutEntity>, nivelUsuario: Int): WorkoutEntity? {
        val deSuNivel = mutableListOf<WorkoutEntity>()
        val delSiguiente = mutableListOf<WorkoutEntity>()
        val pendientes = mutableListOf<WorkoutEntity>()

        for (workout in workouts) {
            if (!workout.isCompletado) {
                pendientes.add(workout)
                if (workout.nivel == nivelUsuario) {
                    deSuNivel.add(workout)
                } else if (workout.nivel == nivelUsuario + 1) {
                    delSiguiente.add(workout)
                }
            }
        }

        if (deSuNivel.isNotEmpty()) {
            return deSuNivel[Random.nextInt(deSuNivel.size)]
        }
        if (delSiguiente.isNotEmpty()) {
            return delSiguiente[Random.nextInt(delSiguiente.size)]
        }
        if (pendientes.isNotEmpty()) {
            return pendientes[Random.nextInt(pendientes.size)]
        }
        return null   // lo ha completado todo
    }

    // ---------------- PINTAR ----------------

    private fun mostrarCabecera(view: View, usuario: UsuarioEntity, foto: Bitmap?) {
        view.findViewById<TextView>(R.id.txtNombreHome).text = usuario.nombre + " " + usuario.apellidos

        val imgFoto = view.findViewById<ImageView>(R.id.imgFotoHome)
        if (foto != null) {
            imgFoto.imageTintList = null
            imgFoto.setPadding(0, 0, 0, 0)
            imgFoto.setImageBitmap(foto)
        } else {
            // Sin foto: silueta genérica
            imgFoto.setImageResource(R.drawable.ic_perfil)
            imgFoto.setPadding(dp(10), dp(10), dp(10), dp(10))
            imgFoto.imageTintList = ColorStateList.valueOf(
                ContextCompat.getColor(requireContext(), R.color.texto_placeholder)
            )
        }
    }

    private fun mostrarEstadisticas(view: View, completados: Int, minutosTotales: Int) {
        view.findViewById<TextView>(R.id.txtCompletadosHome).text = completados.toString()

        // Si pasa de una hora: "1h 4m"; si no: "45m"
        val texto: String
        if (minutosTotales >= 60) {
            texto = getString(R.string.home_tiempo_h, minutosTotales / 60, minutosTotales % 60)
        } else {
            texto = getString(R.string.home_tiempo_m, minutosTotales)
        }
        view.findViewById<TextView>(R.id.txtTiempoHome).text = texto
    }

    // Crea los 5 rombos: el nivel actual con "TÚ" y una raya debajo,
    // los superiores con candado
    private fun pintarNiveles(view: View, nivelUsuario: Int) {
        val fila = view.findViewById<LinearLayout>(R.id.filaNivelesHome)
        fila.removeAllViews()
        val nivelActual = Niveles.posicion(nivelUsuario)
        val blanco = ContextCompat.getColor(requireContext(), R.color.boton_principal_texto)

        for (i in 0..4) {
            val color = ContextCompat.getColor(requireContext(), Niveles.colores[i])

            // Columna de cada nivel
            val columna = LinearLayout(requireContext())
            columna.orientation = LinearLayout.VERTICAL
            columna.gravity = Gravity.CENTER_HORIZONTAL
            columna.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)

            // "TÚ" encima del nivel actual (centrado en la columna)
            val etiqueta = TextView(requireContext())
            etiqueta.setText(R.string.home_tu)
            etiqueta.isAllCaps = true
            etiqueta.textSize = 12f
            etiqueta.setTextColor(blanco)
            etiqueta.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            etiqueta.gravity = Gravity.CENTER
            if (i == nivelActual) {
                etiqueta.visibility = View.VISIBLE
            } else {
                etiqueta.visibility = View.INVISIBLE
            }
            columna.addView(etiqueta)

            // Rombo (o candado si es un nivel superior)
            val icono = ImageView(requireContext())
            val parametrosIcono = LinearLayout.LayoutParams(dp(48), dp(48))
            parametrosIcono.gravity = Gravity.CENTER_HORIZONTAL
            icono.layoutParams = parametrosIcono
            if (i > nivelActual) {
                icono.setImageResource(R.drawable.ic_candado)
            } else {
                icono.setImageResource(R.drawable.ic_rombo)
            }
            icono.setColorFilter(color)
            if (i != nivelActual) {
                icono.alpha = 0.6f
            }
            icono.contentDescription = getString(Niveles.nombres[i])
            columna.addView(icono)

            // Raya debajo del nivel actual
            val raya = View(requireContext())
            val parametrosRaya = LinearLayout.LayoutParams(dp(22), dp(4))
            parametrosRaya.topMargin = dp(6)
            parametrosRaya.gravity = Gravity.CENTER_HORIZONTAL
            raya.layoutParams = parametrosRaya
            raya.setBackgroundColor(blanco)
            if (i == nivelActual) {
                raya.visibility = View.VISIBLE
            } else {
                raya.visibility = View.INVISIBLE
            }
            columna.addView(raya)

            fila.addView(columna)
        }
    }

    private fun mostrarRecomendado(view: View, workout: WorkoutEntity?, numEjercicios: Int, minutos: Int) {
        val tarjeta = view.findViewById<LinearLayout>(R.id.tarjetaRecomendado)
        val txtNombre = view.findViewById<TextView>(R.id.txtRecomendadoNombre)
        val txtDuracion = view.findViewById<TextView>(R.id.txtRecomendadoDuracion)
        val txtEjercicios = view.findViewById<TextView>(R.id.txtRecomendadoEjercicios)
        val filaNivel = view.findViewById<LinearLayout>(R.id.filaRecomendadoNivel)

        if (workout == null) {
            // Lo ha completado todo: fondo del color de experto
            pintarFondoTarjeta(tarjeta, Niveles.coloresClaros[4])
            txtNombre.setText(R.string.home_todo_completado)
            txtDuracion.visibility = View.GONE
            txtEjercicios.visibility = View.GONE
            filaNivel.visibility = View.GONE
            tarjeta.setOnClickListener(null)
            return
        }

        txtNombre.text = workout.nombre
        txtDuracion.text = getString(R.string.home_duracion, minutos)
        txtEjercicios.text = getString(R.string.home_ejercicios, numEjercicios)

        // Fondo con el color claro de su nivel y el nivel con el color fuerte
        val posicion = Niveles.posicion(workout.nivel)
        pintarFondoTarjeta(tarjeta, Niveles.coloresClaros[posicion])

        val color = ContextCompat.getColor(requireContext(), Niveles.colores[posicion])
        val txtNivel = view.findViewById<TextView>(R.id.txtRecomendadoNivel)
        txtNivel.setText(Niveles.nombres[posicion])
        txtNivel.setTextColor(color)
        view.findViewById<ImageView>(R.id.imgRecomendadoNivel).setColorFilter(color)

        // Pulsar la tarjeta abre los ejercicios de ese workout
        tarjeta.setOnClickListener(object : View.OnClickListener {
            override fun onClick(v: View) {
                abrirWorkout(workout.id)
            }
        })
    }

    // Cambia el color del fondo de una tarjeta sin perder las esquinas redondeadas
    private fun pintarFondoTarjeta(tarjeta: View, idColor: Int) {
        tarjeta.backgroundTintList = ColorStateList.valueOf(
            ContextCompat.getColor(requireContext(), idColor)
        )
    }

    // Consejo del día: el mismo durante todo el día, cambia al día siguiente
    private fun mostrarConsejo(view: View) {
        val consejos = resources.getStringArray(R.array.consejos_home)
        val diaDelAnio = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
        view.findViewById<TextView>(R.id.txtConsejoHome).text = consejos[diaDelAnio % consejos.size]
    }

    // Continúa donde lo dejaste: solo se ve si hay un workout a medias
    private fun mostrarContinuar(view: View, workout: WorkoutEntity?, hechos: Int, total: Int) {
        val tarjeta = view.findViewById<LinearLayout>(R.id.tarjetaContinuar)

        if (workout == null) {
            tarjeta.visibility = View.GONE
            return
        }

        tarjeta.visibility = View.VISIBLE
        view.findViewById<TextView>(R.id.txtContinuarNombre).text = workout.nombre
        view.findViewById<ProgressBar>(R.id.barraContinuar).progress = hechos * 100 / total
        view.findViewById<TextView>(R.id.txtContinuarProgreso).text =
            getString(R.string.home_progreso_ejercicios, hechos, total)

        tarjeta.setOnClickListener(object : View.OnClickListener {
            override fun onClick(v: View) {
                abrirWorkout(workout.id)
            }
        })
    }

    // Abre la pantalla de ejercicios de un workout
    private fun abrirWorkout(idWorkout: Long) {
        MenuInferior.abrirSubpantalla(
            requireActivity() as AppCompatActivity,
            EjerciciosFragment.nuevaInstancia(idWorkout)
        )
    }

    // Pasa dp a píxeles
    private fun dp(valor: Int): Int {
        return (valor * resources.displayMetrics.density).toInt()
    }
}