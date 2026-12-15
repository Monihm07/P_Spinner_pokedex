package mx.edu.tesoem.g7s12.p_spinner;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.PopupWindow;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.text.Normalizer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Pantalla principal de la Pokédex.
 *
 * Flujo: al iniciar obtiene la lista de Pokémon y llena el Spinner. Al elegir un
 * Pokémon en el Spinner (o encontrarlo con el buscador) abre una ficha flotante
 * (PopupWindow) y descarga en ella la descripción y la imagen del artículo. Un
 * toque fuera de la ficha la cierra.
 *
 * MEJORA 1: un segundo Spinner (generación) filtra la lista del Spinner principal.
 * MEJORA 2: la lista se guarda en un JSON en getCacheDir() (CachePokedex): se usa
 *           si es reciente o cuando no hay conexión, mostrando su fecha.
 * MEJORA 3: un ViewModel conserva la lista al girar la pantalla.
 */
public class MainActivity extends AppCompatActivity
        implements AdapterView.OnItemSelectedListener {

    private static final String TAG = "Pokedex"; // etiqueta de los mensajes en Logcat

    // La caché se considera vigente durante 24 horas; después se vuelve a descargar
    private static final long VIGENCIA_CACHE_MS = 24L * 60 * 60 * 1000;

    // Vistas de activity_main.xml
    private View raiz;
    private MaterialToolbar barraSuperior;
    private TextInputLayout campoBusqueda;
    private TextInputEditText textoBusqueda;
    private Button botonBuscar;
    private Spinner spinnerPokemon;
    private Spinner spinnerGeneracion;
    private Button botonVerFicha;
    private LinearProgressIndicator indicadorCarga;
    private TextView textoEstado;
    private Button botonReintentar;

    // Datos: lista que muestra el Spinner (posición 0 = marcador) y su adaptador
    private final List<Pokemon> pokedex = new ArrayList<>();
    private PokemonSpinnerAdapter adaptador;
    private WikiDexCliente wikidex;

    // Lista completa (sin marcador); «pokedex» solo guarda lo filtrado
    private final List<Pokemon> catalogo = new ArrayList<>();

    // Rango de números nacionales por generación (índice 0 = todas)
    private static final int[] GEN_INICIO = {1, 1, 152, 252, 387, 494, 650, 722, 810, 906};
    private static final int[] GEN_FIN = {9999, 151, 251, 386, 493, 649, 721, 809, 905, 1025};

    // Mejoras 2 y 3: caché en disco, ViewModel y texto con la fecha de los datos
    private CachePokedex cache;
    private PokedexViewModel modelo;
    private String textoFecha = "";

    // Ficha flotante abierta (null si no hay) y número de la petición vigente
    private PopupWindow fichaFlotante;
    private int solicitudActual = 0;

    // ------------------------------------------------------------------ Ciclo de vida
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());
        setContentView(R.layout.activity_main);

        wikidex = new WikiDexCliente();
        cache = new CachePokedex(this);
        // El ViewModel es el mismo objeto aunque la Activity se vuelva a crear
        modelo = new ViewModelProvider(this).get(PokedexViewModel.class);
        enlazarVistas();

        // Borde a borde: la raíz deja espacio para las barras del sistema y el teclado
        int separacionLista =
                getResources().getDimensionPixelSize(R.dimen.separacion_lista_spinner);
        ViewCompat.setOnApplyWindowInsetsListener(raiz, (v, insets) -> {
            int tipos = WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.ime();
            Insets barras = insets.getInsets(tipos);
            v.setPadding(barras.left, barras.top, barras.right, barras.bottom);

            // El Spinner calcula el alto de su lista ignorando la barra de
            // navegación; como la lista de 1025 Pokémon llega al fondo, Android la
            // sube esa altura y tapa el Spinner. Se compensa sumando la altura de
            // la barra al desplazamiento vertical de la lista.
            int barraNavegacion =
                    insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom;
            spinnerPokemon.setDropDownVerticalOffset(separacionLista + barraNavegacion);
            return insets;
        });

        configurarBarraSuperior();
        configurarBuscador();
        configurarSpinner();
        configurarGeneracion();
        configurarCarga();
        cargarPokedex(false); // false: usa ViewModel o caché si es posible
    }

    @Override
    protected void onDestroy() {
        cerrarFicha();      // evita «window leaked» si la ficha sigue abierta
        wikidex.cerrar();   // detiene hilos y descarta respuestas pendientes
        super.onDestroy();
    }

    private void enlazarVistas() {
        raiz = findViewById(R.id.main);
        barraSuperior = findViewById(R.id.barraSuperior);
        campoBusqueda = findViewById(R.id.campoBusqueda);
        textoBusqueda = findViewById(R.id.textoBusqueda);
        botonBuscar = findViewById(R.id.botonBuscar);
        spinnerPokemon = findViewById(R.id.spinnerPokemon);
        spinnerGeneracion = findViewById(R.id.spinnerGeneracion);
        botonVerFicha = findViewById(R.id.botonVerFicha);
        indicadorCarga = findViewById(R.id.indicadorCarga);
        textoEstado = findViewById(R.id.textoEstado);
        botonReintentar = findViewById(R.id.botonReintentar);
    }

    // ------------------------------------------------------------------ Barra superior
    private void configurarBarraSuperior() {
        // La acción del menú (app:menu) fuerza una nueva descarga desde WikiDex
        barraSuperior.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.accion_recargar) {
                cargarPokedex(true);
                return true;
            }
            return false;
        });
    }

    // ------------------------------------------------------------------ Buscador
    private void configurarBuscador() {
        botonBuscar.setOnClickListener(v -> buscarPokemon());

        // La tecla «Buscar» del teclado (imeOptions="actionSearch") equivale al botón
        textoBusqueda.setOnEditorActionListener((v, accion, evento) -> {
            if (accion == EditorInfo.IME_ACTION_SEARCH) {
                buscarPokemon();
                return true;
            }
            return false;
        });

        // Al escribir de nuevo se borran el error y el contador anteriores
        textoBusqueda.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int i, int c, int d) {
            }

            @Override
            public void onTextChanged(CharSequence s, int i, int a, int c) {
                campoBusqueda.setError(null);
                campoBusqueda.setHelperText(getString(R.string.ayuda_busqueda));
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
    }

    /**
     * Busca por nombre (completo o parcial, sin distinguir mayúsculas ni acentos)
     * o por número. Selecciona la coincidencia en el Spinner y abre su ficha. Si
     * se vuelve a pulsar Buscar con el mismo texto, avanza a la siguiente
     * coincidencia (de forma cíclica). La búsqueda se hace dentro de la
     * generación elegida en el Spinner de generación.
     */
    private void buscarPokemon() {
        Editable editable = textoBusqueda.getText();
        String escrito = editable != null ? editable.toString().trim() : "";
        String consulta = normalizar(escrito);
        if (consulta.isEmpty()) {
            campoBusqueda.setError(getString(R.string.error_busqueda_vacia));
            return;
        }

        // Posiciones del Spinner que coinciden (la 0 es el marcador y se omite)
        List<Integer> coincidencias = new ArrayList<>();
        for (int i = 1; i < pokedex.size(); i++) {
            if (coincide(pokedex.get(i), consulta)) {
                coincidencias.add(i);
            }
        }
        if (coincidencias.isEmpty()) {
            campoBusqueda.setError(
                    getString(R.string.error_sin_coincidencias, escrito));
            return;
        }

        // Primera coincidencia posterior a la selección actual; si no hay, la primera
        int actual = spinnerPokemon.getSelectedItemPosition();
        int indice = 0;
        for (int k = 0; k < coincidencias.size(); k++) {
            if (coincidencias.get(k) > actual) {
                indice = k;
                break;
            }
        }

        campoBusqueda.setError(null);
        campoBusqueda.setHelperText(getString(R.string.ayuda_coincidencia,
                indice + 1, coincidencias.size()));
        ocultarTeclado();
        seleccionarYMostrar(coincidencias.get(indice));
    }

    /** Solo dígitos: compara con el número; si no, busca el texto en el nombre. */
    private static boolean coincide(Pokemon pokemon, String consulta) {
        if (consulta.matches("\\d+")) {
            String sinCeros = consulta.replaceFirst("^0+(?!$)", ""); // «025» → «25»
            return String.valueOf(pokemon.getNumero()).equals(sinCeros);
        }
        return normalizar(pokemon.getNombre()).contains(consulta);
    }

    // ------------------------------------------------------------------ Spinner
    private void configurarSpinner() {
        // La posición 0 es un marcador: la selección inicial no abre ninguna ficha
        pokedex.add(Pokemon.marcador(getString(R.string.spinner_marcador)));
        adaptador = new PokemonSpinnerAdapter(this, pokedex);
        spinnerPokemon.setAdapter(adaptador);
        spinnerPokemon.setOnItemSelectedListener(this);

        // onItemSelected no se repite si se elige la MISMA posición:
        // este botón reabre la ficha del Pokémon elegido
        botonVerFicha.setOnClickListener(v -> {
            Pokemon elegido = (Pokemon) spinnerPokemon.getSelectedItem();
            if (elegido != null && !elegido.esMarcador()) {
                mostrarFicha(elegido);
            }
        });
    }

    /** Se invoca al elegir un elemento distinto del anterior (dedo o setSelection). */
    @Override
    public void onItemSelected(AdapterView<?> padre, View vista,
                               int posicion, long id) {
        Pokemon pokemon = adaptador.getItem(posicion);
        boolean esPokemon = pokemon != null && !pokemon.esMarcador();
        botonVerFicha.setEnabled(esPokemon);
        if (esPokemon) {
            mostrarFicha(pokemon);
        }
    }

    /** Se invoca si la selección desaparece, por ejemplo si el adaptador se vacía. */
    @Override
    public void onNothingSelected(AdapterView<?> padre) {
        botonVerFicha.setEnabled(false);
    }

    /** Selecciona una posición; si ya estaba elegida, abre la ficha directamente. */
    private void seleccionarYMostrar(int posicion) {
        if (spinnerPokemon.getSelectedItemPosition() == posicion) {
            mostrarFicha(pokedex.get(posicion));
        } else {
            spinnerPokemon.setSelection(posicion); // → onItemSelected → mostrarFicha
        }
    }

    // ------------------------------------------------------------------ Generación
    private void configurarGeneracion() {
        ArrayAdapter<CharSequence> adaptadorGen = ArrayAdapter.createFromResource(
                this, R.array.generaciones, R.layout.item_spinner_seleccion);
        adaptadorGen.setDropDownViewResource(R.layout.item_spinner_seleccion);
        spinnerGeneracion.setAdapter(adaptadorGen);
        spinnerGeneracion.setOnItemSelectedListener(
                new AdapterView.OnItemSelectedListener() {
                    @Override
                    public void onItemSelected(AdapterView<?> padre, View vista,
                                               int posicion, long id) {
                        aplicarFiltroGeneracion(posicion);
                    }

                    @Override
                    public void onNothingSelected(AdapterView<?> padre) {
                    }
                });
    }

    /** Llena el Spinner principal solo con los Pokémon de la generación elegida. */
    private void aplicarFiltroGeneracion(int generacion) {
        if (catalogo.isEmpty()) {
            return; // aún no hay lista
        }
        cerrarFicha();
        Pokemon marcador = pokedex.get(0);
        pokedex.clear();
        pokedex.add(marcador);
        for (Pokemon p : catalogo) {
            if (p.getNumero() >= GEN_INICIO[generacion]
                    && p.getNumero() <= GEN_FIN[generacion]) {
                pokedex.add(p);
            }
        }
        adaptador.notifyDataSetChanged();
        spinnerPokemon.setSelection(0);
        botonVerFicha.setEnabled(false);
        // Línea 1: cuántos se muestran. Línea 2: fecha y origen de los datos
        textoEstado.setText(getString(R.string.estado_generacion,
                pokedex.size() - 1, catalogo.size()) + "\n" + textoFecha);
    }

    // ------------------------------------------------------------------ Carga
    private void configurarCarga() {
        botonReintentar.setOnClickListener(v -> cargarPokedex(true));
    }

    /**
     * Obtiene la lista de Pokémon con este orden de prioridad:
     *  1. ViewModel: ya está en memoria (por ejemplo, tras girar la pantalla).
     *  2. Caché JSON en disco, si tiene menos de 24 horas.
     *  3. WikiDex por Internet; si se guarda con éxito, actualiza la caché.
     *  4. Si no hay red o falla la descarga, la caché aunque sea antigua.
     *
     * @param forzar true cuando el usuario pulsa Recargar o Reintentar: se omiten
     *               los pasos 1 y 2 y se intenta descargar de nuevo.
     */
    private void cargarPokedex(boolean forzar) {
        cerrarFicha();

        // 1) Memoria: sobrevive al giro de pantalla
        if (!forzar && modelo.tieneDatos()) {
            mostrarLista(modelo.getLista(), modelo.getFecha(),
                    R.string.estado_fecha_cache);
            return;
        }

        // 2) Disco: caché reciente
        final CachePokedex.Contenido guardado = cache.leer();
        if (!forzar && guardado != null
                && System.currentTimeMillis() - guardado.fecha < VIGENCIA_CACHE_MS) {
            mostrarLista(guardado.lista, guardado.fecha, R.string.estado_fecha_cache);
            return;
        }

        // 3) Internet (con la caché antigua como respaldo)
        if (!hayConexion()) {
            usarCacheOMostrarError(guardado, getString(R.string.error_sin_conexion));
            return;
        }
        indicadorCarga.show();
        textoEstado.setText(R.string.estado_cargando);
        botonReintentar.setVisibility(View.GONE);
        spinnerPokemon.setEnabled(false);
        spinnerGeneracion.setEnabled(false);
        botonBuscar.setEnabled(false);

        wikidex.obtenerPokedex(new WikiDexCliente.Respuesta<List<Pokemon>>() {
            @Override
            public void exito(List<Pokemon> lista) {
                long ahora = System.currentTimeMillis();
                cache.guardar(lista, ahora);
                mostrarLista(lista, ahora, R.string.estado_fecha_red);
            }

            @Override
            public void error(Exception causa) {
                usarCacheOMostrarError(guardado,
                        getString(R.string.error_carga, causa.getMessage()));
            }
        });
    }

    /** Muestra la caché (aunque sea antigua) si existe; si no, el mensaje de error. */
    private void usarCacheOMostrarError(CachePokedex.Contenido guardado, String error) {
        if (guardado != null) {
            mostrarLista(guardado.lista, guardado.fecha,
                    R.string.aviso_sin_conexion_cache);
        } else {
            mostrarError(error);
        }
    }

    /** Pone la lista en pantalla, la guarda en el ViewModel y anota su fecha. */
    private void mostrarLista(List<Pokemon> lista, long fecha, int textoOrigen) {
        String fechaTexto = new SimpleDateFormat("dd/MM/yyyy HH:mm",
                Locale.getDefault()).format(new Date(fecha));
        textoFecha = getString(textoOrigen, fechaTexto);

        modelo.guardar(lista, fecha);
        catalogo.clear();
        catalogo.addAll(lista);

        spinnerGeneracion.setEnabled(true);
        aplicarFiltroGeneracion(
                Math.max(0, spinnerGeneracion.getSelectedItemPosition()));

        spinnerPokemon.setEnabled(true);
        botonBuscar.setEnabled(true);
        botonReintentar.setVisibility(View.GONE);
        indicadorCarga.hide();
        barraSuperior.setSubtitle(getResources().getQuantityString(
                R.plurals.subtitulo_total, lista.size(), lista.size()));
    }

    private void mostrarError(String mensaje) {
        indicadorCarga.hide();
        textoEstado.setText(mensaje);
        botonReintentar.setVisibility(View.VISIBLE);
    }

    // ------------------------------------------------------------------ Ficha flotante
    /**
     * Abre la ficha del Pokémon en un PopupWindow: un contenedor flotante sobre
     * la Activity. La cabecera se llena al instante con los datos de la lista; la
     * descripción y la imagen llegan después desde WikiDex (cargarDescripcion).
     */
    private void mostrarFicha(Pokemon pokemon) {
        cerrarFicha();

        // El contenido aún no tiene padre: lo tendrá dentro de la ventana flotante
        View contenido = getLayoutInflater().inflate(R.layout.popup_pokemon, null);
        TextView textoNumero = contenido.findViewById(R.id.textoNumero);
        TextView textoNombre = contenido.findViewById(R.id.textoNombre);
        textoNumero.setText(pokemon.getNumeroFormateado());
        textoNombre.setText(pokemon.getNombre());

        // Un Chip por tipo; sin style, el tema aplica Widget.Material3.Chip.Assist
        ChipGroup grupoTipos = contenido.findViewById(R.id.grupoTipos);
        for (String tipo : pokemon.getTipos()) {
            Chip chip = new Chip(this);
            chip.setText(tipo);
            chip.setClickable(false);
            EstiloTipos.aplicar(chip, tipo);
            grupoTipos.addView(chip);
        }

        // Ancho: pantalla menos los márgenes, sin pasar del máximo (tabletas)
        int margen = getResources().getDimensionPixelSize(R.dimen.margen_ficha);
        int ancho = Math.min(
                getResources().getDisplayMetrics().widthPixels - 2 * margen,
                getResources().getDimensionPixelSize(R.dimen.ancho_maximo_ficha));

        // focusable = true (4.º argumento): la ventana recibe el foco; con
        // setOutsideTouchable(true) un toque fuera de ella la cierra (y Atrás)
        PopupWindow ficha = new PopupWindow(contenido, ancho,
                ViewGroup.LayoutParams.WRAP_CONTENT, true);
        ficha.setOutsideTouchable(true);
        ficha.setBackgroundDrawable(
                AppCompatResources.getDrawable(this, R.drawable.bg_ficha_flotante));
        ficha.setElevation(getResources().getDimension(R.dimen.elevacion_ficha));
        ficha.setAnimationStyle(android.R.style.Animation_Dialog);
        ficha.setOnDismissListener(() -> {
            if (fichaFlotante == ficha) {
                fichaFlotante = null;
                solicitudActual++; // las respuestas que lleguen tarde ya no se aplican
            }
        });
        fichaFlotante = ficha;
        ficha.showAtLocation(raiz, Gravity.CENTER, 0, 0);

        cargarDescripcion(pokemon, contenido);
    }

    // ------------------------------------------------------------------ Descripción
    private void cargarDescripcion(Pokemon pokemon, View contenido) {
        final int solicitud = ++solicitudActual;
        LinearProgressIndicator progreso = contenido.findViewById(R.id.progresoDetalle);
        TextView descripcion = contenido.findViewById(R.id.textoDescripcion);
        ImageView imagen = contenido.findViewById(R.id.imagenPokemon);
        Button botonWikidex = contenido.findViewById(R.id.botonAbrirWikidex);

        wikidex.obtenerDetalle(pokemon.getNombre(),
                new WikiDexCliente.Respuesta<DetallePokemon>() {
                    @Override
                    public void exito(DetallePokemon detalle) {
                        if (solicitud != solicitudActual) {
                            return; // la ficha se cerró o ya se abrió otra
                        }
                        progreso.setVisibility(View.GONE); // GONE: no deja hueco en la ficha
                        descripcion.setText(detalle.getDescripcion().isEmpty()
                                ? getString(R.string.ficha_sin_descripcion)
                                : detalle.getDescripcion());
                        configurarAcciones(botonWikidex, detalle.getUrlPagina());
                        if (detalle.getUrlImagen() != null) {
                            cargarImagen(pokemon, detalle.getUrlImagen(), imagen, solicitud);
                        }
                    }

                    @Override
                    public void error(Exception causa) {
                        if (solicitud == solicitudActual) {
                            progreso.setVisibility(View.GONE);
                            descripcion.setText(
                                    getString(R.string.ficha_error, causa.getMessage()));
                        }
                    }
                });
    }

    /** Segunda petición: la miniatura del artículo. */
    private void cargarImagen(Pokemon pokemon, String url, ImageView imagen,
                              int solicitud) {
        wikidex.descargarImagen(url, new WikiDexCliente.Respuesta<Bitmap>() {
            @Override
            public void exito(Bitmap bitmap) {
                if (solicitud == solicitudActual) {
                    imagen.setPadding(0, 0, 0, 0);
                    imagen.setImageBitmap(bitmap);
                }
            }

            @Override
            public void error(Exception causa) {
                // Se conserva el icono genérico y el fallo queda en Logcat
                Log.w(TAG, "Sin imagen para " + pokemon.getNombre(), causa);
            }
        });
    }

    // ------------------------------------------------------------------ Acciones
    /** Habilita «Ver en WikiDex»: abre el artículo con un Intent implícito. */
    private void configurarAcciones(Button botonWikidex, String urlPagina) {
        botonWikidex.setEnabled(true);
        botonWikidex.setOnClickListener(v -> {
            cerrarFicha();
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(urlPagina)));
            } catch (ActivityNotFoundException sinNavegador) {
                Snackbar.make(raiz, R.string.error_sin_navegador,
                        Snackbar.LENGTH_LONG).show();
            }
        });
    }

    private void cerrarFicha() {
        if (fichaFlotante != null) {
            fichaFlotante.dismiss(); // dispara el OnDismissListener
        }
    }

    // ------------------------------------------------------------------ Utilidades
    /**
     * Minúsculas, sin acentos y solo letras o dígitos:
     * «Flabébé» → «flabebe», «Mr. Mime» → «mrmime».
     */
    private static String normalizar(String texto) {
        String sinAcentos = Normalizer.normalize(texto, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        return sinAcentos.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
    }

    /** true si la red activa ofrece Internet (requiere ACCESS_NETWORK_STATE). */
    private boolean hayConexion() {
        ConnectivityManager red = getSystemService(ConnectivityManager.class);
        NetworkCapabilities capacidades =
                red.getNetworkCapabilities(red.getActiveNetwork());
        return capacidades != null && capacidades.hasCapability(
                NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }

    private void ocultarTeclado() {
        WindowCompat.getInsetsController(getWindow(), textoBusqueda)
                .hide(WindowInsetsCompat.Type.ime());
        textoBusqueda.clearFocus();
    }
}
