// =====================================================================
// SeriesAdapter
// Conecta la lista de Series (datos de ROOM) con el RecyclerView.
// Rellena cada tarjeta (item_Serie.xml) con nombre, series, minutos,
// color del nivel y si está completado, y avisa al Fragment de los clics.
// =====================================================================
package es.elorrieta.app.gym_app.ui.adapter

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import es.elorrieta.app.gym_app.R
import es.elorrieta.app.gym_app.database.SerieEntity

// Un Serie + datos calculados a partir de sus series
data class SerieItem(
    val serie: SerieEntity,
    val reps: Int,
    val segundos: Int
)

class SeriesAdapter(
    private var series: MutableList<SerieItem>
) : RecyclerView.Adapter<SeriesAdapter.SerieViewHolder>() {


    // Color del nivel del workout (para la franja de la izquierda)
    var colorNivel: Int = Color.GRAY

    // ViewHolder: guarda las vistas de cada tarjeta
    class SerieViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val fondoItem: LinearLayout = view.findViewById(R.id.fondoItem)
        val franjaNivel: View = view.findViewById(R.id.franjaNivel)
        val txtNombre: TextView = view.findViewById(R.id.txtNombreSerie)
        val txtInfo: TextView = view.findViewById(R.id.txtInfoSerie)
    }

    // 1. Crea una tarjeta vacía con el diseño de item_serie.xml
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SerieViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_serie, parent, false)
        return SerieViewHolder(view)
    }

    // 2. Rellena la tarjeta de la posición indicada
    override fun onBindViewHolder(holder: SerieViewHolder, position: Int) {
        val item = series[position]
        val contexto = holder.itemView.context

        holder.txtNombre.text = item.serie.nombre
        holder.txtInfo.text = contexto.getString(R.string.serie_resumen, item.reps, item.segundos)
        holder.franjaNivel.setBackgroundColor(colorNivel)
    }

    // 3. Cuántas tarjetas hay
    override fun getItemCount(): Int {
        return series.size
    }

    // 4. Cambia la lista y repinta
    fun update(nuevosSeries: MutableList<SerieItem>) {
        series = nuevosSeries
        notifyDataSetChanged()
    }
}