package mx.edu.tesoem.g7s12.p_spinner;

import androidx.lifecycle.ViewModel;

import java.util.ArrayList;
import java.util.List;

/**
 * MEJORA 3: ViewModel (androidx.lifecycle) que conserva la lista de Pokémon.
 *
 * Al girar la pantalla Android destruye y vuelve a crear la Activity, pero el
 * ViewModel sobrevive a ese cambio de configuración. Así la lista no se vuelve
 * a descargar ni a leer del disco cada vez que el usuario gira el teléfono.
 */
public class PokedexViewModel extends ViewModel {

    private List<Pokemon> lista = new ArrayList<>();
    private long fecha; // cuándo se obtuvo la lista (milisegundos)

    public boolean tieneDatos() {
        return !lista.isEmpty();
    }

    public void guardar(List<Pokemon> nueva, long fechaDescarga) {
        lista = new ArrayList<>(nueva); // copia: no depende de la lista original
        fecha = fechaDescarga;
    }

    public List<Pokemon> getLista() {
        return lista;
    }

    public long getFecha() {
        return fecha;
    }
}
