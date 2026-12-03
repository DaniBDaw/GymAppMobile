// =====================================================================
// EntrenadorAdapter
// Adapter de las listas del Entrenador (sirve para workouts y para
// ejercicios). Cada fila: franja de color, título, subtítulo y botones
// de editar y borrar. Avisa al Fragment de los clics.
// =====================================================================
package es.elorrieta.app.gym_app.ui.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import es.elorrieta.app.gym_app.R

// Lo que se pinta en cada fila (id = id del workout o del ejercicio en ROOM)
data class FilaEntrenador(
    val id: Long,
    val titulo: String,
    val subtitulo: String,
    val color: Int
)

class EntrenadorAdapter(
    private var filas: MutableList<FilaEntrenador>,
    private val listener: FilaListener
) : RecyclerView.Adapter<EntrenadorAdapter.FilaViewHolder>() {

    // El Fragment implementa esto para enterarse de los clics
    interface FilaListener {
        fun alPulsar(fila: FilaEntrenador)
        fun alEditar(fila: FilaEntrenador)
        fun alBorrar(fila: FilaEntrenador)
    }

    // ViewHolder: guarda las vistas de cada fila
    class FilaViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val franja: View = view.findViewById(R.id.franjaFila)
        val txtTitulo: TextView = view.findViewById(R.id.txtTituloFila)
        val txtSubtitulo: TextView = view.findViewById(R.id.txtSubtituloFila)
        val btnEditar: ImageView = view.findViewById(R.id.btnEditarFila)
        val btnBorrar: ImageView = view.findViewById(R.id.btnBorrarFila)
    }

    // 1. Crea una fila vacía con el diseño de item_entrenador.xml
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): FilaViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_entrenador, parent, false)
        return FilaViewHolder(view)
    }

    // 2. Rellena la fila de la posición indicada
    override fun onBindViewHolder(holder: FilaViewHolder, position: Int) {
        val fila = filas[position]

        holder.txtTitulo.text = fila.titulo
        holder.txtSubtitulo.text = fila.subtitulo
        holder.franja.setBackgroundColor(fila.color)

        holder.itemView.setOnClickListener(object : View.OnClickListener {
            override fun onClick(v: View) {
                listener.alPulsar(fila)
            }
        })

        holder.btnEditar.setOnClickListener(object : View.OnClickListener {
            override fun onClick(v: View) {
                listener.alEditar(fila)
            }
        })

        holder.btnBorrar.setOnClickListener(object : View.OnClickListener {
            override fun onClick(v: View) {
                listener.alBorrar(fila)
            }
        })
    }

    // 3. Cuántas filas hay
    override fun getItemCount(): Int {
        return filas.size
    }

    // 4. Cambia la lista y repinta
    fun update(nuevasFilas: MutableList<FilaEntrenador>) {
        filas = nuevasFilas
        notifyDataSetChanged()
    }
}