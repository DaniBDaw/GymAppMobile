// =====================================================================
// CompletadosAdapter
// Adapter del RecyclerView de la pantalla Completados (historial).
// Cada tarjeta se pinta con el color claro de su nivel; el rombo,
// el nombre del nivel y el check con el color fuerte.
// =====================================================================
package es.elorrieta.app.gym_app.ui.adapter

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import es.elorrieta.app.gym_app.R
import es.elorrieta.app.gym_app.util.Niveles

// Datos que necesita cada fila (ya calculados en el Fragment)
data class CompletadoItem(
    val id: Long,
    val nombre: String,
    val nivel: Int,
    val minutos: Int,
    val numEjercicios: Int
)

class CompletadosAdapter(
    private var lista: List<CompletadoItem>,
    private val alPulsar: (CompletadoItem) -> Unit
) : RecyclerView.Adapter<CompletadosAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tarjeta: LinearLayout = view.findViewById(R.id.tarjetaCompletado)
        val imgNivel: ImageView = view.findViewById(R.id.imgNivelCompletado)
        val txtNombre: TextView = view.findViewById(R.id.txtNombreCompletado)
        val txtNivel: TextView = view.findViewById(R.id.txtNivelCompletado)
        val txtDetalle: TextView = view.findViewById(R.id.txtDetalleCompletado)
        val imgCheck: ImageView = view.findViewById(R.id.imgCheckCompletado)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_completado, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = lista[position]
        val contexto = holder.itemView.context
        val posicion = Niveles.posicion(item.nivel)

        // Colores del nivel
        val colorFuerte = ContextCompat.getColor(contexto, Niveles.colores[posicion])
        val colorClaro = ContextCompat.getColor(contexto, Niveles.coloresClaros[posicion])

        holder.tarjeta.backgroundTintList = ColorStateList.valueOf(colorClaro)
        holder.imgNivel.setColorFilter(colorFuerte)
        holder.imgCheck.setColorFilter(colorFuerte)

        // Textos
        holder.txtNombre.text = item.nombre
        holder.txtNivel.setText(Niveles.nombres[posicion])
        holder.txtNivel.setTextColor(colorFuerte)
        holder.txtDetalle.text = contexto.getString(
            R.string.completados_detalle, item.minutos, item.numEjercicios
        )

        // Pulsar la tarjeta
        holder.tarjeta.setOnClickListener(object : View.OnClickListener {
            override fun onClick(v: View) {
                alPulsar(item)
            }
        })
    }

    override fun getItemCount(): Int {
        return lista.size
    }

    // Cambia la lista (al filtrar) y refresca
    fun update(nuevaLista: List<CompletadoItem>) {
        lista = nuevaLista
        notifyDataSetChanged()
    }
}