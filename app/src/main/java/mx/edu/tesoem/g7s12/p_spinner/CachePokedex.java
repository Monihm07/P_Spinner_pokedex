package mx.edu.tesoem.g7s12.p_spinner;

import android.content.Context;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * MEJORA 2: caché de la Pokédex en un archivo JSON dentro de getCacheDir().
 *
 * Guarda la lista descargada de WikiDex junto con la fecha de la descarga. Así la
 * app puede abrir sin volver a consultar el servidor y también funcionar sin
 * conexión mostrando la fecha de la última actualización.
 *
 * Formato del archivo:
 * { "fecha": 1765460000000,
 *   "pokemon": [ { "numero": 25, "nombre": "Pikachu", "tipos": ["Eléctrico"] }, ... ] }
 */
public class CachePokedex {

    private static final String TAG = "CachePokedex";
    private static final String ARCHIVO = "pokedex_cache.json";

    /** Lo que se lee del archivo: la lista y el momento en que se descargó. */
    public static class Contenido {
        public final List<Pokemon> lista;
        public final long fecha; // milisegundos desde 1970

        Contenido(List<Pokemon> lista, long fecha) {
            this.lista = lista;
            this.fecha = fecha;
        }
    }

    private final File archivo;

    public CachePokedex(Context contexto) {
        // getCacheDir(): carpeta privada de la app; Android puede vaciarla si
        // falta espacio, por eso la app siempre sabe volver a descargar
        archivo = new File(contexto.getCacheDir(), ARCHIVO);
    }

    /** Guarda la lista con la fecha indicada. Si falla, solo lo anota en Logcat. */
    public void guardar(List<Pokemon> lista, long fecha) {
        try {
            JSONArray arreglo = new JSONArray();
            for (Pokemon p : lista) {
                JSONObject objeto = new JSONObject();
                objeto.put("numero", p.getNumero());
                objeto.put("nombre", p.getNombre());
                objeto.put("tipos", new JSONArray(p.getTipos()));
                arreglo.put(objeto);
            }
            JSONObject raiz = new JSONObject();
            raiz.put("fecha", fecha);
            raiz.put("pokemon", arreglo);

            try (FileOutputStream salida = new FileOutputStream(archivo)) {
                salida.write(raiz.toString().getBytes(StandardCharsets.UTF_8));
            }
        } catch (Exception causa) {
            Log.w(TAG, "No se pudo guardar la caché", causa);
        }
    }

    /** Devuelve el contenido guardado, o null si no hay archivo o está dañado. */
    public Contenido leer() {
        if (!archivo.exists()) {
            return null;
        }
        try {
            String texto = new String(
                    Files.readAllBytes(archivo.toPath()), StandardCharsets.UTF_8);
            JSONObject raiz = new JSONObject(texto);
            JSONArray arreglo = raiz.getJSONArray("pokemon");

            List<Pokemon> lista = new ArrayList<>();
            for (int i = 0; i < arreglo.length(); i++) {
                JSONObject objeto = arreglo.getJSONObject(i);
                JSONArray tiposJson = objeto.getJSONArray("tipos");
                List<String> tipos = new ArrayList<>();
                for (int k = 0; k < tiposJson.length(); k++) {
                    tipos.add(tiposJson.getString(k));
                }
                lista.add(new Pokemon(
                        objeto.getInt("numero"), objeto.getString("nombre"), tipos));
            }
            if (lista.isEmpty()) {
                return null;
            }
            return new Contenido(lista, raiz.getLong("fecha"));
        } catch (Exception causa) {
            Log.w(TAG, "La caché está dañada y se ignora", causa);
            return null;
        }
    }
}
